package io.legado.app.ui.map.crossing.engine

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * 战役选仗目录原始条目（纯 JVM）。
 *
 * 由壳层适配层产出：[key] 为战役资产键（文件名去扩展名 / 仓库 key，对应
 * [CampaignJsonSource.read] 入参），[json] 为该战役 JSON 原文；读取失败传 null。
 * 引擎层不碰 assets / Context，清单枚举与读取都在壳层完成。
 */
data class CampaignCatalogRaw(
    val key: String,
    val json: String?,
)

/**
 * 战役选仗目录数据源端口（纯 JVM，reader 注入）。
 *
 * 为什么接口注入：目录枚举（assets 列表 / 文件扫描 / 远端清单）属平台侧能力，
 * 引擎层只消费原始条目列表；换数据源时目录装配逻辑不动。实现返回空列表表示空目录，
 * 不得返回 null。
 */
fun interface CampaignCatalogSource {
    fun load(): List<CampaignCatalogRaw>
}

/**
 * 选仗目录条目（清单元数据，不含运行态与地形栅格）。
 *
 * @param key 战役资产键；JSON 缺 `id` 时回落到原始 key，[CampaignRepository.load] 按此键取 JSON。
 * @param title 战役名；JSON 缺 / 空白时回落 [TITLE_FALLBACK]。
 * @param era 时期 / 年代；JSON 缺 / 空白时回落 [ERA_FALLBACK]。
 * @param sideNames 对阵双方展示名（取 sides[].name，按 JSON 顺序保留）；缺 sides 为空列表。
 */
data class CampaignCatalogEntry(
    val key: String,
    val title: String,
    val era: String,
    val sideNames: List<String>,
)

/**
 * 战役选仗清单仓库（纯 JVM，GOTY 单 11）。
 *
 * 职责：把注入端口给出的原始条目解析成目录元数据（key/title/era/side），
 * 供选仗界面展示；缺字段给兜底文案，坏 JSON / 读取异常降级不抛，条目按 id 去重。
 *
 * 边界：不引 Android Context / assets；不解析 armies / events / victory 运行态，
 * 不批量解码 heightMap 栅格（单 11 风险边界）；不缓存目录，每次 [entries] 重新装配，
 * 避免壳层拿到陈旧快照。
 */
class CampaignCatalog(
    private val source: CampaignCatalogSource,
) {

    /**
     * 目录端口故障台账：枚举 / 解析层抛错降级不崩，异常类别（异常类名）记入本表供排查静默缺件，
     * 不再空吞。仅诊断用，不参与条目取舍判定。队列无锁追加，适配并发枚举 / 解析；
     * 快照 getter 另成新表，不把内部队列引用泄给调用方。
     */
    private val loadFaults = ConcurrentLinkedQueue<String>()

    /** 目录端口故障台账只读副本；空表 = 本次目录通路无枚举 / 解析异常。 */
    fun catalogDiagnostics(): List<String> = loadFaults.toList()

    /**
     * 当前目录条目；空源 / 读取异常均返回空列表，永不返回 null。
     * 去重口径：同一 id（JSON `id`，空白回落原始 key）只保留首次出现，顺序与源列表一致。
     */
    fun entries(): List<CampaignCatalogEntry> {
        val raw = try {
            source.load()
        } catch (t: Throwable) {
            // 枚举 / 读取层抛错（缺目录、解码异常等）按空目录降级；异常类别留痕进台账，不穿透到壳层。
            loadFaults.add("目录枚举失败：${t.javaClass.simpleName}")
            emptyList()
        }
        val seen = HashSet<String>()
        val out = mutableListOf<CampaignCatalogEntry>()
        for (item in raw) {
            val entry = parse(item) ?: continue
            if (!seen.add(entry.key)) continue
            out += entry
        }
        return out
    }

    /** 解析单条原始条目；id 空白到无法回源时返回 null，丢弃坏行不崩。 */
    private fun parse(item: CampaignCatalogRaw): CampaignCatalogEntry? {
        val rawKey = item.key.trim()
        val obj = rootObject(item.json, rawKey)
        val id = str(obj, "id") ?: rawKey
        if (id.isBlank()) return null
        val title = str(obj, "title") ?: TITLE_FALLBACK
        val era = str(obj, "era") ?: ERA_FALLBACK
        val sides = obj?.let { sideNames(it) }.orEmpty()
        return CampaignCatalogEntry(
            key = id,
            title = title,
            era = era,
            sideNames = sides,
        )
    }

    /** 解析根节点为对象；空串 / 非 JSON / 根非对象 / 解析异常均回落 null，不抛。 */
    private fun rootObject(json: String?, rawKey: String): JsonObject? {
        if (json.isNullOrBlank()) return null
        val root = try {
            JsonParser.parseString(json)
        } catch (t: Throwable) {
            loadFaults.add("条目「$rawKey」JSON 解析失败：${t.javaClass.simpleName}")
            return null
        }
        return root?.takeIf { it.isJsonObject }?.asJsonObject
    }

    /** 读对象内字符串字段；非 primitive / 空白回落 null，不做类型强转猜测。 */
    private fun str(obj: JsonObject?, field: String): String? {
        val el: JsonElement? = obj?.get(field)
        if (el == null || !el.isJsonPrimitive) return null
        val v = el.asString.trim()
        return v.ifBlank { null }
    }

    /** 抽取 sides 数组各方展示名；非对象成员 / 空白名跳过，顺序保留。 */
    private fun sideNames(obj: JsonObject): List<String> {
        val sides: JsonArray = obj.get("sides")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return emptyList()
        val names = mutableListOf<String>()
        for (el in sides) {
            if (!el.isJsonObject) continue
            val name = el.asJsonObject.get("name")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                .orEmpty()
                .trim()
            if (name.isNotBlank()) names += name
        }
        return names
    }

    private companion object {
        /** 标题兜底：与 CampaignJsonParser 标题缺省口径「未名之战」一致。 */
        const val TITLE_FALLBACK = "未名之战"

        /** 年代兜底：与工程内「待考」缺件口径一致，不臆造年份。 */
        const val ERA_FALLBACK = "年代待考"
    }
}
