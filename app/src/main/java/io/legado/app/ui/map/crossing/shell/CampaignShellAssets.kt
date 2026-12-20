package io.legado.app.ui.map.crossing.shell

import io.legado.app.help.data.DataAssets
import io.legado.app.ui.map.crossing.engine.CampaignCatalog
import io.legado.app.ui.map.crossing.engine.CampaignCatalogRaw
import io.legado.app.ui.map.crossing.engine.CampaignCatalogSource
import io.legado.app.ui.map.crossing.engine.CampaignJsonSource
import io.legado.app.ui.map.crossing.engine.CampaignRepository
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * 战役资产读取口（壳层注入先例对齐 RelativityAssetReader）：生产走 [DataAssets]，
 * 单测可注假实现；引擎端口只收字符串 / 条目列表，不引 Android Context / AssetManager。
 */
fun interface CampaignAssetReader {
    fun readText(path: String): String?
}

/** 目录枚举口：列出目录下条目文件名（含扩展名）；缺目录返空列表。 */
fun interface CampaignAssetLister {
    fun list(dir: String): Array<String>
}

/**
 * 壳层战役资产装配适配（P2-10 选仗目录接线）。
 *
 * 职责：在壳层完成 assets 枚举与读取，把引擎两个端口（[CampaignJsonSource] /
 * [CampaignCatalogSource]）接上；引擎层不碰 AssetManager、不扫文件系统。
 * 目录不缓存控制器：点选装配每次经 [CampaignRepository.load] 重新生成独立实例，
 * 避免两次装配共享运行态串态（Repository 注释口径）。
 */
object CampaignShellAssets {

    /** 战役资产目录（相对 assets/ 根，无前缀 assets/）。 */
    internal const val DIR = "map/campaigns"

    /** 生产读取实现：数据包优先 / 内置回落，缺失返 null。 */
    private val productionReader = CampaignAssetReader { DataAssets.readText(it) }
    private val productionLister = CampaignAssetLister { DataAssets.list(it) }

    /**
     * 资产读取故障台账：读取口抛错按缺资产降级返 null，异常类别（异常类名）记入本表供排查
     * 静默缺件，不再空吞。仅诊断用；壳层 / 引擎的降级取舍口径不变。
     * 队列无锁追加，适配目录枚举与 JSON 读取并发调用；快照 getter 另成新表，不泄内部引用。
     */
    private val assetFaults = ConcurrentLinkedQueue<String>()

    /** 资产读取故障台账只读副本；空表 = 本次资产通路无读取异常。 */
    fun assetDiagnostics(): List<String> = assetFaults.toList()

    /**
     * 选仗目录源：枚举 [DIR] 下 .json 条目，逐条读原文；读取异常 json 置 null 交引擎
     * 目录解析兜底（坏 JSON / 缺 id 由 CampaignCatalog.parse 丢弃，不崩）。
     */
    fun catalogSource(
        reader: CampaignAssetReader = productionReader,
        lister: CampaignAssetLister = productionLister,
    ): CampaignCatalogSource = CampaignCatalogSource {
        enumerateJsonFiles(lister).mapNotNull { fileName ->
            val key = normalizeCampaignKey(fileName) ?: return@mapNotNull null
            val raw = try {
                reader.readText("$DIR/$key.json")
            } catch (t: Throwable) {
                assetFaults.add("读取资产「$DIR/$key.json」失败：${t.javaClass.simpleName}")
                null
            }
            CampaignCatalogRaw(key, raw)
        }
    }

    /** 战役 JSON 源：按 key 取 <DIR>/<key>.json；缺资产 / 读取异常返 null，交装配兜底链。 */
    fun jsonSource(reader: CampaignAssetReader = productionReader): CampaignJsonSource =
        CampaignJsonSource { key ->
            normalizeCampaignKey(key)?.let { normalized ->
                try {
                    reader.readText("$DIR/$normalized.json")
                } catch (t: Throwable) {
                    assetFaults.add("读取资产「$DIR/$normalized.json」失败：${t.javaClass.simpleName}")
                    null
                }
            }
        }

    /** 目录仓库：注入枚举口 + 读取口，entries 每次重新装配不缓存快照。 */
    fun catalog(
        reader: CampaignAssetReader = productionReader,
        lister: CampaignAssetLister = productionLister,
    ): CampaignCatalog = CampaignCatalog(catalogSource(reader, lister))

    /** 装配仓库：注入 JSON 口，load 每次重新装配独立控制器。 */
    fun repository(reader: CampaignAssetReader = productionReader): CampaignRepository =
        CampaignRepository(jsonSource(reader))

    /** 枚举目录下 .json 文件名；缺目录 / 异常返空列表；按名排序兜底。 */
    internal fun enumerateJsonFiles(lister: CampaignAssetLister): List<String> =
        runCatching { lister.list(DIR) }
            .getOrDefault(emptyArray())
            .filter { it.endsWith(".json", ignoreCase = true) }
            .sorted()

    /**
     * 文件名 → 战役 key 归一化：去扩展名、去空白、小写；空白 / 仅扩展名（如「.json」）返 null。
     * 与 [CampaignJsonSource.read] 入参口径一致，避免 key 归一不一致导致整表静默缺资产。
     * 无扩展名的入参（已是归一化 key，如 catalog 条目 key 回传 jsonSource）按整串归一，
     * 不能回落空串误判为 null——否则 jsonSource("empty") 静默返 null 整表缺资产。
     */
    internal fun normalizeCampaignKey(fileName: String?): String? {
        val trimmed = fileName?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val base = trimmed.substringBeforeLast('.', missingDelimiterValue = trimmed)
        val key = base.trim().lowercase()
        return key.ifBlank { null }
    }
}
