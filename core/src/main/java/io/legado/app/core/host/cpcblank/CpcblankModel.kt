package io.legado.app.core.host.cpcblank

/**
 * 空态与非法态归因模型（纯 JVM 纯数据，全程整数；不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 数据回源：events.json 的 events[] 计数、base_areas.json 的 areas[] 计数、
 * chishui_phases.json 的 phases[] 计数与 long_march.json 的 segments[] 序号域；
 * 本层入参一律是上游已解析好的整数，不读 JSON、不引 java.time。
 */

/**
 * 空态归因输入。
 *
 * @property eventCount 事件条数（events[] 已解析计数）；负值判非法，零落空态。
 * @property yearStart 起始整数年；与 [yearEnd] 倒置判非法，不夹紧。
 * @property yearEnd 结束整数年；小于 [yearStart] 判非法。
 * @property segIndex 段序号（segments[] 序号域）；越界判非法。
 * @property segmentCount 段总数；负值判非法，零落空态。
 * @property nowMs 调用方下发的时刻戳（毫秒），本包不取系统钟。
 */
data class BlankQuery(
    val eventCount: Int,
    val yearStart: Int,
    val yearEnd: Int,
    val segIndex: Int,
    val segmentCount: Int,
    val nowMs: Long,
)

/**
 * 归因结论（不可变，外部只读；全部字段非空，禁 null 兜底）。
 *
 * @property messageKey 空态/就绪文案键，供壳层回查文案表。
 * @property adviceKey 处置建议键，供壳层回查建议表。
 * @property eventCount 入参事件条数原值回显。
 * @property yearStart 入参起年原值回显。
 * @property yearEnd 入参止年原值回显。
 * @property segIndex 入参段序号原值回显。
 * @property segmentCount 入参段总数原值回显。
 */
data class BlankResolution(
    val messageKey: String,
    val adviceKey: String,
    val eventCount: Int,
    val yearStart: Int,
    val yearEnd: Int,
    val segIndex: Int,
    val segmentCount: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [CpcblankHost]。 */
sealed interface CpcblankEvent {

    /** 按计数、年份区间与段序号归因。 */
    data class Inspect(val query: BlankQuery) : CpcblankEvent

    /** 复位：清空归因结论，累计统计不清零。 */
    data object Reset : CpcblankEvent
}

/** 归因标记：READY 就绪；SPARSE 过疏；EMPTY_* 三种空态；INVALID 非法。 */
enum class BlankMark {
    READY,
    SPARSE,
    EMPTY_EVENTS,
    EMPTY_SEGMENTS,
    EMPTY_YEAR,
    INVALID,
}

/**
 * 宿主四态（sealed，禁 null 兜底）：
 * [Ready] 就绪；[Degraded] 条目过疏建议放宽筛选；[Empty] 命中三种空态之一；
 * [Failed] 年份倒置 / 序号越界 / 计数为负，携带原因码与时刻戳。
 */
sealed interface BlankStage {

    /** 就绪，携带归因结论。 */
    data class Ready(val resolution: BlankResolution) : BlankStage

    /** 过疏降级，携带归因结论。 */
    data class Degraded(val resolution: BlankResolution) : BlankStage

    /** 空态，携带归因结论。 */
    data class Empty(val resolution: BlankResolution) : BlankStage

    /** 非法入参；reason 为原因码，nowMs 为下发时刻戳。 */
    data class Failed(val reason: String, val nowMs: Long) : BlankStage
}
