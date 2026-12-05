package io.legado.app.ui.map.globe.astro.data

import android.content.res.AssetManager
import io.legado.app.ui.map.globe.astro.layer.AsterismGroup
import io.legado.app.ui.map.globe.astro.layer.AsterismMember
import io.legado.app.ui.map.globe.astro.layer.FieldEntry
import java.io.File
import java.util.HashMap
import java.util.LinkedHashSet

/**
 * 星表懒加载门面（接线层，§十二.5）：`assets/astro/stars.csv` → [StarCatalog.fromAssets]
 * → [StarStore]，进程内只解析一次；帧循环只读缓存引用，不在每帧重建目录数组。
 *
 * 〔失败口径（§七.6、§十三.1）〕assets 缺失 / 损坏 / 零行时，[StarCatalog.fromAssets]
 * 已收敛为 `isPlaceholder = true` 的空目录；本门面照样包成 [StarStore] 缓存住，渲染器
 * 见到占位标志回落种子 9173 程序化散点 + 示意横幅，绝不向上抛、绝不每帧重试重建。
 *
 * 〔不持有 Context〕只吃应用级 [AssetManager] 资源句柄，不存 Activity / Context 引用；
 * DAO 一律传空：关系路径（星官成员 / 分野反查）回落内置 CSV 解析表或空列表不崩，
 * Room 注入留 AppDatabase 接线单（见交接项），本单不新建全局可变单例持有 Activity。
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
            val entries = loadFieldEntries(assets)
            val members = loadMemberMap(assets)
            val groups = loadAsterismGroups(assets)
            val store = StarStore(catalog, null, null, null, entries, members, groups)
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
    private fun loadFieldEntries(assets: AssetManager?): List<FieldEntry> {
        if (assets == null) return emptyList()
        return try {
            assets.open("astro/field_allocations.csv").bufferedReader().useLines { lines ->
                val out = ArrayList<FieldEntry>()
                var header = true
                for (line in lines) {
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
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 解析星官锚点成员表：星官内码 → 成员星主键列表；读不出回落空表。 */
    private fun loadMemberMap(assets: AssetManager?): Map<String, List<Long>> {
        if (assets == null) return emptyMap()
        return try {
            val map = HashMap<String, MutableList<Long>>()
            assets.open("astro/asterism_members.csv").bufferedReader().useLines { lines ->
                var header = true
                for (line in lines) {
                    if (header) { header = false; continue }
                    if (line.isBlank()) continue
                    val f = line.split(',')
                    if (f.size < 3) continue
                    // 列序：asterismId,memberIndex,starId,...；starId 在 f[2]，f[1] 是位次名（非数字）。
                    val starId = f[2].toLongOrNull() ?: continue
                    map.getOrPut(f[0]) { ArrayList() }.add(starId)
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * 解析星官组：`asterisms.csv`（code,name,parentGroup,source）+
     * `asterism_members.csv`（asterismId,memberIndex,starId,linkToNext,...）。
     * 读不出 / 缺列回落空表，不抛；成员序保持文件序，星官线按 linkToNext 连接。
     */
    private fun loadAsterismGroups(assets: AssetManager?): List<AsterismGroup> {
        if (assets == null) return emptyList()
        val meta = HashMap<String, Pair<String, String?>>()
        try {
            assets.open("astro/asterisms.csv").bufferedReader().useLines { lines ->
                var header = true
                for (line in lines) {
                    if (header) { header = false; continue }
                    if (line.isBlank()) continue
                    val f = line.split(',')
                    if (f.size < 2) continue
                    meta[f[0]] = f[1] to f.getOrNull(2).orEmpty().ifBlank { null }
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        val members = HashMap<String, MutableList<AsterismMember>>()
        try {
            assets.open("astro/asterism_members.csv").bufferedReader().useLines { lines ->
                var header = true
                for (line in lines) {
                    if (header) { header = false; continue }
                    if (line.isBlank()) continue
                    val f = line.split(',')
                    if (f.size < 4) continue
                    val starId = f[2].toLongOrNull() ?: continue
                    members.getOrPut(f[0]) { ArrayList() }.add(
                        AsterismMember(
                            starId = starId,
                            memberIndex = f[1],
                            linkToNext = f[3].trim() == "1",
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        val codes = LinkedHashSet<String>()
        meta.keys.forEach { codes.add(it) }
        members.keys.forEach { codes.add(it) }
        return codes.map { code ->
            val (name, parent) = meta[code] ?: code to null
            AsterismGroup(code = code, name = name, parentGroup = parent, members = members[code].orEmpty())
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
