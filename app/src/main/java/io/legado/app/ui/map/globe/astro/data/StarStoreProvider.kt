package io.legado.app.ui.map.globe.astro.data

import android.content.res.AssetManager
import io.legado.app.data.appDb
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.map.globe.astro.layer.AsterismGroup
import io.legado.app.ui.map.globe.astro.layer.AsterismMember
import io.legado.app.ui.map.globe.astro.layer.FieldEntry
import java.io.File

/**
 * 星表懒加载门面（接线层，§十二.5）：`assets/astro/stars.csv` → [StarCatalog.fromAssets]
 * → [StarStore]，进程内只解析一次；帧循环只读缓存引用，不在每帧重建目录数组。
 *
 * 〔失败口径（§七.6、§十三.1）〕assets 缺失 / 损坏 / 零行时，[StarCatalog.fromAssets]
 * 已收敛为 `isPlaceholder = true` 的空目录；本门面照样包成 [StarStore] 缓存住，渲染器
 * 见到占位标志回落种子 9173 程序化散点 + 示意横幅，绝不向上抛、绝不每帧重试重建。
 *
 * 〔不持有 Context〕只吃应用级 [AssetManager] 资源句柄，不存 Activity / Context 引用；
 * Room DAO 经 `appDb` 懒加载取用，取 DB 失败（纯 JVM 单测 / 库未开）回落 null，
 * 关系路径回落内置 CSV 解析表或空列表不崩。
 */
object StarStoreProvider {

    @Volatile
    private var cached: StarStore? = null

    @Volatile
    private var attempted: Boolean = false

    /**
     * 金字塔缓存根目录（B 件错误态可注入入口）。生产由宿主注入
     * `File(context.filesDir, "astro/pyramid")`；纯 JVM 单测可把临时坏片目录赋给本字段，
     * 触发链据此构造 Corrupt 片并出错误帧。null = 未注入，金字塔层回 Missing，不抛。
     */
    @Volatile
    var pyramidCacheDir: File? = null

    /**
     * 金字塔远程片源基址（宿主 / 配置层可覆盖；null = 纯本地缓存，缺片直接 Missing）。
     *
     * 默认指向仓库 raw 发布目录。基址属部署侧关切（回滚 / tag / 镜像源都要改它），故挂在
     * 本接线门面而不是数据层 [StarCatalog]：目录层不硬编码分支，避免旧包取到错片；换源 / 自测
     * 在首次 [get] 之前覆盖本字段即可，注入动作发生在宿主装配期。
     */
    @Volatile
    var pyramidRemoteBase: String? = DEFAULT_PYRAMID_REMOTE_BASE

    private val lock = Any()

    /**
     * 取星表；首次调用同步解析 assets，之后直接返回缓存。
     * @param assets Compose 侧 `LocalContext.current.assets`；null 时目录进占位态。
     */
    fun get(assets: AssetManager?): StarStore {
        cached?.let { return it }
        synchronized(lock) {
            cached?.let { return it }
            val catalog = StarCatalog.fromAssets(assets)
            // 接线期把当前远程基址带进目录层；目录层自身不持有默认分支地址。
            catalog.pyramidRemoteBase = pyramidRemoteBase
            val entries = loadFieldEntries()
            val groups = loadAsterismGroups()
            val members = groups.associate { it.code to it.members.map { m -> m.starId } }
            // Room DAO 注入：实体星等 / 距离行与关系反查走 `appDb`；取库异常（单测 / 未开库）
            // 回落 null，StarStore 内部关系查询回落内置表 / 空列表，不向上抛、不崩。
            val starDao = runCatching { appDb.starDao }.getOrNull()
            val asterismDao = runCatching { appDb.asterismDao }.getOrNull()
            val fieldDao = runCatching { appDb.fieldAllocationDao }.getOrNull()
            val store = StarStore(catalog, starDao, asterismDao, fieldDao, entries, members, groups)
            attempted = true
            cached = store
            return store
        }
    }

    /** 错误态重试：清掉缓存与已试标志，下次 [get] 重新解析内置表（§七.7 一次性提示可重试）。 */
    fun invalidate() {
        synchronized(lock) {
            cached = null
            attempted = false
        }
    }

    /** 是否已尝试过加载（占位态也算已尝试；状态面 / 自检报告用）。 */
    fun hasAttempted(): Boolean = attempted

    /** 解析分野表；读不出 / 缺列时回落空列表，不抛。 */
    private fun loadFieldEntries(): List<FieldEntry> {
        // 为什么走门面：分野 CSV 可能随数据包下发，不能直读内置 assets；DataAssets 包优先、内置回落，
        // 缺件返 null。缺件表现：分野层按空表走程序化散点，不抛 FileNotFoundException、不向 UI 层冒泡。
        val text = DataAssets.readText("astro/field_allocations.csv") ?: return emptyList()
        return try {
            val out = ArrayList<FieldEntry>()
            var header = true
            for (line in text.lines()) {
                if (header) { header = false; continue }
                if (line.isBlank()) continue
                val f = line.split(',')
                if (f.size < 5) continue
                out += FieldEntry(
                    asterismCode = f[0],
                    regionName = f[1],
                    stateName = f[2].ifBlank { null },
                    source = f[3].ifBlank { null },
                    isVariant = f[4].trim().equals("True", ignoreCase = true),
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * 解析星官组：`asterisms.csv`（code / name / parentGroup）+ `asterism_members.csv`
     *（asterismId / memberIndex / starId / linkToNext）。读不出 / 缺列回落空表，不抛；
     * 成员序名与连线标志保留，供星官内容线与选中名竖排消费。
     */
    private fun loadAsterismGroups(): List<AsterismGroup> {
        val memberText = DataAssets.readText("astro/asterism_members.csv") ?: return emptyList()
        val memberByCode = HashMap<String, MutableList<AsterismMember>>()
        var header: List<String>? = null
        var codeCol = 0
        var indexCol = 1
        var starCol = 2
        var linkCol = 3
        for (line in memberText.lines()) {
            if (line.isBlank()) continue
            val f = line.split(",")
            if (header == null) {
                header = f
                codeCol = f.indexOf("asterismId").let { if (it >= 0) it else 0 }
                indexCol = f.indexOf("memberIndex").let { if (it >= 0) it else 1 }
                starCol = f.indexOf("starId").let { if (it >= 0) it else 2 }
                linkCol = f.indexOf("linkToNext").let { if (it >= 0) it else 3 }
                continue
            }
            if (f.size <= maxOf(codeCol, starCol, indexCol, linkCol)) continue
            val starId = f[starCol].toLongOrNull() ?: continue
            memberByCode.getOrPut(f[codeCol]) { ArrayList() } += AsterismMember(
                starId = starId,
                memberIndex = f[indexCol],
                linkToNext = f[linkCol] == "1" || f[linkCol].toBooleanStrictOrNull() == true,
            )
        }
        val nameText = DataAssets.readText("astro/asterisms.csv") ?: return emptyList()
        return try {
            val out = ArrayList<AsterismGroup>()
            var headerSkipped = false
            for (line in nameText.lines()) {
                if (!headerSkipped) { headerSkipped = true; continue }
                if (line.isBlank()) continue
                val f = line.split(",")
                if (f.size < 3) continue
                val code = f[0]
                out += AsterismGroup(
                    code = code,
                    name = f[1],
                    parentGroup = f[2].ifBlank { null },
                    members = memberByCode[code].orEmpty(),
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * 默认发布片基址：仓库 `data/pyramid/` 的只读公开 raw 端点，不带 token、不写仓库。
     * 回滚旧分支 / 走 tag / 换镜像源时必须覆盖 [pyramidRemoteBase]，故默认值只在本接线层
     * 出现，数据层 [StarCatalog] 不硬编码分支。
     */
    const val DEFAULT_PYRAMID_REMOTE_BASE: String =
        "https://raw.githubusercontent.com/bqdlz676/legado/main/data/pyramid"
}
