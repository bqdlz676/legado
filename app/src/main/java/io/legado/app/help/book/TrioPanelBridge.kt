package io.legado.app.help.book

/**
 * KNOW-TRIO-01 · 人物志 / 地点志 / 事件志四要素合一面板数据桥（纯 JVM 聚合器）。
 *
 * 规格 §6.1：点沙盘对象弹「地点 + 人物 + 事件 + 原典出处」；数据带 `source` +
 * `confidence(high|medium|low)` 并逐项登记版权与史实来源；缺条目回落「未收录」卡不弹空。
 *
 * 分工：本件只做跨志聚合与兜底裁决，不读资产、不持 Context；地点快照来自 D3
 * `help.place.PlaceDict`，人物快照来自 D2 `help.person.PersonDirectory`，事件快照来自
 * 事件志分片索引。沙盘弹窗 UI（PlaceMapActivity 宿主）归地图域装配，按 [TrioPanel] 渲染。
 */

/** 三源置信口径：high 3/3 默认命中；medium 2/3 待校；low ≤1/3 待考·不进默认。 */
enum class TrioConfidence(val wire: String, val label: String, val canDefault: Boolean) {
    HIGH("high", "", true),
    MEDIUM("medium", "待校", true),
    LOW("low", "待考·来源冲突", false);

    companion object {
        fun of(raw: String?): TrioConfidence = when (raw?.trim()?.lowercase()) {
            "high" -> HIGH
            "medium" -> MEDIUM
            else -> LOW
        }
    }
}

/** 地点志条目：地点名 + 沿革注记 + 出处 + 置信。 */
data class TrioPlace(
    val placeId: String,
    val name: String,
    val note: String,
    val source: String,
    val confidence: TrioConfidence,
)

/** 人物志条目：人名 + 关系角色（如 主角 / 配角 / 籍贯人物）+ 出处 + 置信。 */
data class TrioPerson(
    val personId: String,
    val name: String,
    val role: String,
    val source: String,
    val confidence: TrioConfidence,
)

/** 事件志条目：事件名 + 章节定位 + 出处 + 置信。 */
data class TrioEvent(
    val eventId: String,
    val title: String,
    val chapter: String,
    val source: String,
    val confidence: TrioConfidence,
)

/**
 * 合一面板结论。
 *
 * @param place    地点要素；缺条目为 null
 * @param persons  相关人物清单（可空）
 * @param events   相关事件清单（可空）
 * @param citation 原典出处串（篇 / 卷 / 行锚点）
 * @param missing  是否缺条目：true 时宿主挂「未收录」卡
 * @param message  兜底文案；有地点要素为空串
 */
data class TrioPanel(
    val place: TrioPlace?,
    val persons: List<TrioPerson>,
    val events: List<TrioEvent>,
    val citation: String,
    val missing: Boolean,
    val message: String,
)

object TrioPanelBridge {

    /** 缺条目兜底文案：不弹空卡。 */
    const val MISSING_MESSAGE: String = "未收录"

    /**
     * 聚合四要素。
     *
     * 兜底口径：
     * - 地点为空 / 无名 → 整面板落 [MISSING_MESSAGE] 未收录卡，人物 / 事件清单照常带出但不冒充地点命中；
     * - 人物 / 事件清单为空列表即可，不塞假条目；
     * - 每条人物 / 事件必须带 source 与 confidence；聚合器不补造出处。
     */
    fun assemble(
        place: TrioPlace?,
        persons: List<TrioPerson>,
        events: List<TrioEvent>,
        citation: String,
    ): TrioPanel {
        val placeMissing = place == null || place.name.isBlank()
        return TrioPanel(
            place = place?.takeIf { it.name.isNotBlank() },
            persons = persons,
            events = events,
            citation = citation.trim(),
            missing = placeMissing,
            message = if (placeMissing) MISSING_MESSAGE else "",
        )
    }

    /** 按地点名快速构造缺条目面板（宿主查无此地时的兜底出口）。 */
    fun missing(reason: String = MISSING_MESSAGE): TrioPanel =
        TrioPanel(null, emptyList(), emptyList(), "", missing = true, message = reason)
}
