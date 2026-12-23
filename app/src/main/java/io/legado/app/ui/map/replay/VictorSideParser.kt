package io.legado.app.ui.map.replay

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 沙盘败方轨数据解析（纯 JVM，沿用仓内既有 Gson；不引 Android 资源、不加三方依赖）。
 *
 * 职责边界：只做「推演数据源原始 JSON → 胜方/败方阵营 ID + 置信度」的纯解析，
 * 不接 [Campaign] 模型、不接导演层运行态反推；解析结果由既有数据管道灌入
 * [Campaign.victorSideId]，运行态 / 投降事件反推仍由 ReplayDirector.resolveVictorSideId 收口。
 *
 * 兜底口径（对齐 CampaignJsonParser 铁律）：空串、非 JSON、根节点非对象、字段类型完全
 * 不匹配，一律不抛异常——解析层返回 null 或未知事实，由调用方走既有兜底分支，不在本层猜。
 */

/** 胜负事实置信度；整组事实按最弱口径记档。 */
enum class Confidence {
    /** 字段明确给出胜 / 败方 ID，两侧互不矛盾。 */
    Exact,

    /** 一方由字段明确给出，另一方依据同一份 JSON 里的阵营集合反推得出。 */
    Inferred,

    /** 字段自相矛盾、两侧都缺或类型完全对不上：宁可不下结论，不猜。 */
    Unknown,
}

/**
 * 一场战役的胜负阵营事实（解析层产出的不可变快照）。
 *
 * @param victorSideId 胜方阵营 ID；null = 解析层未能确认
 * @param loserSideId 败方阵营 ID；null = 解析层未能确认
 * @param confidence 整组事实置信度；只要有一侧是反推得来，整组按 [Confidence.Inferred] 记
 */
data class CampaignSideFacts(
    val victorSideId: String?,
    val loserSideId: String?,
    val confidence: Confidence,
)

/**
 * 胜 / 败方字段解析器（纯逻辑层，无状态）。
 *
 * 兼容口径：
 * - 胜方键名：victor / winner / victorySide / 胜方 / 获胜方 / 胜；
 * - 败方键名：loser / defeated / 败方 / 战败方；
 * - 既有资产别名：嵌套 victory 容器内 `side` / `sideId`（campaign JSON `victory.side`，
 *   `victory.target` 是败方主帅军 id、不是阵营 id，本解析器不读它）；
 * - 取值形态：字符串 ID、数字 ID、{"id": "...", "name": "..."} 对象；
 * - 键名也可能落在 victory / result / outcome / ending 这类嵌套容器内（只搜一层，不递归）。
 */
object VictorSideParser {

    /** 最近一次解析失败的异常类别与消息（纯 JVM 诊断留痕；不接 Android 日志，供自检 / 测试读取）。 */
    @Volatile
    var lastParseFailure: String? = null
        private set

    /** 胜方候选键名，按此顺序首次命中即采信；中英混写兼容各素材口径。 */
    private val VICTOR_KEYS = listOf("victor", "winner", "victorySide", "胜方", "获胜方", "胜")

    /** 败方候选键名，同上顺序匹配。 */
    private val LOSER_KEYS = listOf("loser", "defeated", "败方", "战败方")

    /** 胜负结果可能嵌套在这些容器对象里；只进一层，避免把无关嵌套表误当胜负字段。 */
    private val NESTED_CONTAINERS = listOf("victory", "result", "outcome", "ending")

    /**
     * 既有战役资产别名：嵌套 victory 容器内胜方键写作 `side` / `sideId`（对齐 campaign JSON
     * `victory.side`，见 docs/数据-战役R1）。只在嵌套容器内认，顶层不放宽，避免把 sides 数组
     * 的 side 字段误当胜负键；败方侧不认此别名，防止把 victory.side 误判成败方。
     */
    private val NESTED_SIDE_ALIASES = listOf("side", "sideId")

    /**
     * 对外入口：只取胜方阵营 ID。
     * @return 胜方 ID；输入空 / 非 JSON / 字段缺失或类型错位时返回 null，由调用方走既有兜底。
     */
    fun parseVictorSide(raw: String?): String? = parseCampaignSide(raw)?.victorSideId

    /**
     * 接线层专用：把解析事实折算成 Campaign.victorSideId 可写值。
     *
     * 适用条件：数据管道构造 Campaign 时调用；Exact / Inferred 才写值，Unknown（自相矛盾 /
     * 字段缺失 / 类型错位 / 非 JSON）回落 null，让 ReplayDirector 四层优先级继续往下兜底，
     * 不用猜出来的值污染剧本预设位；空白串 ID 同样回落 null。
     */
    fun resolveVictorSideId(rawJson: String?): String? {
        val facts = parseCampaignSide(rawJson) ?: return null
        if (facts.confidence == Confidence.Unknown) return null
        return facts.victorSideId?.trim()?.ifBlank { null }
    }

    /**
     * 对外入口：解析胜 / 败方整组事实。
     *
     * 推导规则：
     * 1. 两侧都有且不矛盾 → 直接采信，置信度 [Confidence.Exact]；
     * 2. 只有胜方 → 若阵营集合已知且恰有另一方，反推败方；反推不出则败方留 null；
     * 3. 只有败方 → 同理反推胜方；
     * 4. 两侧都有但指向同一个 ID（同一阵营既是胜方又是败方）→ 判定自相矛盾：
     *    两侧一起置 null、置信度 [Confidence.Unknown]。
     *
     * 规则 4 的理由：字段打架时，下游无论采信哪一侧都会灌进错误事实；解析层不替素材圆谎，
     * 两侧清空后由调用方回到运行态反推 / OWN 视角兜底（见 ReplayDirector.resolveVictorSideId），
     * 不在本层猜一个胜方。
     *
     * @return 事实快照；输入空 / 非 JSON / 根节点非对象时返回 null。
     */
    fun parseCampaignSide(rawJson: String?): CampaignSideFacts? {
        if (rawJson.isNullOrBlank()) return null

        val root = try {
            JsonParser.parseString(rawJson)
        } catch (e: Throwable) {
            // 非 JSON（截断、串味、注释残留等）：整份事实不可用；异常类别留痕后回落调用方既有兜底，不抛穿透。
            lastParseFailure = "${e.javaClass.simpleName}: ${e.message}"
            return null
        }
        if (root == null || root.isJsonNull || !root.isJsonObject) return null
        val obj = root.asJsonObject

        val victorId = resolveSideId(firstVictorElement(obj))
        val loserId = resolveSideId(firstElement(obj, LOSER_KEYS))

        // 规则 4：自相矛盾——两侧字段指向同一个 ID，事实不可用，整体退回未知。
        if (victorId != null && loserId != null && victorId == loserId) {
            return CampaignSideFacts(null, null, Confidence.Unknown)
        }

        val sideIds = readSideIds(obj)

        // 规则 2 / 3：单侧给出时，用同一份 JSON 的阵营集合反推另一侧；集合里排除已给出的一侧。
        val inferredLoser = loserId ?: sideIds.firstOrNull { it != victorId }
        val inferredVictor = victorId ?: sideIds.firstOrNull { it != loserId }

        val inferred = (victorId == null && inferredVictor != null) ||
            (loserId == null && inferredLoser != null)

        return when {
            inferredVictor == null && inferredLoser == null ->
                CampaignSideFacts(null, null, Confidence.Unknown)
            inferred ->
                CampaignSideFacts(inferredVictor, inferredLoser, Confidence.Inferred)
            else ->
                CampaignSideFacts(inferredVictor, inferredLoser, Confidence.Exact)
        }
    }

    /**
     * 败方取值：顶层键优先，顶层没有再到嵌套容器里找一层；只认契约败方键名，
     * 不放宽 [NESTED_SIDE_ALIASES]，避免把 victory.side 误判成败方。
     * 返回 JsonNull 视为缺失，交给 [resolveSideId] 统一回落 null。
     */
    private fun firstElement(obj: JsonObject, keys: List<String>): JsonElement? {
        keys.firstNotNullOfOrNull { obj.get(it)?.takeIf { el -> !el.isJsonNull } }
            ?.let { return it }

        for (container in NESTED_CONTAINERS) {
            val wrapper = obj.get(container) ?: continue
            if (!wrapper.isJsonObject) continue
            val nested = wrapper.asJsonObject
            keys.firstNotNullOfOrNull { nested.get(it)?.takeIf { el -> !el.isJsonNull } }
                ?.let { return it }
        }
        return null
    }

    /**
     * 胜方取值：契约键名优先；顶层没有再进嵌套容器，先匹配契约键名，再匹配既有资产别名
     * `side` / `sideId`（即 campaign JSON `victory.side`）。别名只在嵌套容器内生效。
     */
    private fun firstVictorElement(obj: JsonObject): JsonElement? {
        VICTOR_KEYS.firstNotNullOfOrNull { obj.get(it)?.takeIf { el -> !el.isJsonNull } }
            ?.let { return it }

        for (container in NESTED_CONTAINERS) {
            val wrapper = obj.get(container) ?: continue
            if (!wrapper.isJsonObject) continue
            val nested = wrapper.asJsonObject
            VICTOR_KEYS.firstNotNullOfOrNull { nested.get(it)?.takeIf { el -> !el.isJsonNull } }
                ?.let { return it }
            NESTED_SIDE_ALIASES.firstNotNullOfOrNull { nested.get(it)?.takeIf { el -> !el.isJsonNull } }
                ?.let { return it }
        }
        return null
    }

    /**
     * 取值形态归一：字符串 ID / 数字 ID / {"id","name"} 对象都归一为字符串 ID。
     * 类型错位（数组、对象缺 id、JsonNull）返回 null，不抛；数字 ID 走 primitive 的字面量串。
     */
    private fun resolveSideId(el: JsonElement?): String? {
        if (el == null || el.isJsonNull) return null

        if (el.isJsonObject) {
            val sideObj = el.asJsonObject
            return listOf("id", "sideId")
                .firstNotNullOfOrNull { key ->
                    sideObj.get(key)?.takeIf { it.isJsonPrimitive }
                        ?.asString?.trim()?.ifBlank { null }
                }
        }

        if (el.isJsonPrimitive) {
            return try {
                el.asString.trim().ifBlank { null }
            } catch (_: Throwable) {
                // 个别 primitive 强转（如布尔 / 异常字符）会抛；类型错位一律回落 null。
                null
            }
        }

        // 数组等其它形态不是合法阵营 ID，交给上层按缺失处理。
        return null
    }

    /**
     * 读同一份 JSON 里的阵营集合：优先顶层 `sides`（对象取 id/sideId，原始值取字面量），
     * 其次 `armies` 里的 `side`/`sideId`/`id` 字段；取不到或类型错位返回空集合，不抛。
     * 反推只在集合恰有「另一方」时成立，三方以上混战不猜，避免把盟军误判成败方。
     */
    private fun readSideIds(obj: JsonObject): List<String> {
        val ids = mutableListOf<String>()
        collectSideIds(obj, "sides", ids, listOf("id", "sideId"))
        if (ids.isEmpty()) {
            collectSideIds(obj, "armies", ids, listOf("side", "sideId", "id"))
        }
        return ids.distinct()
    }

    /** 遍历指定数组键，把每项里的阵营 ID 收进 [sink]；非数组 / 类型错位整体跳过。 */
    private fun collectSideIds(
        obj: JsonObject,
        key: String,
        sink: MutableList<String>,
        objectKeys: List<String>,
    ) {
        val el = obj.get(key) ?: return
        if (!el.isJsonArray) return

        el.asJsonArray.forEach { item ->
            val id = when {
                item.isJsonNull -> null
                item.isJsonObject -> objectKeys.firstNotNullOfOrNull { k ->
                    item.asJsonObject.get(k)?.takeIf { it.isJsonPrimitive }
                        ?.asString?.trim()?.ifBlank { null }
                }
                item.isJsonPrimitive -> try {
                    item.asString.trim().ifBlank { null }
                } catch (_: Throwable) {
                    null
                }
                else -> null
            }
            if (id != null) sink += id
        }
    }
}
