package io.legado.app.core.host.cpcaxis

/**
 * 百年双线时间轴模型（纯 JVM 纯数据，全程整数；不持有任何 UI / 平台类型，不引用其他 host 包）。
 *
 * 数据回源：events.json 的 events[] 条目，年份口径取 `year`、月日口径取 `month` / `day`；
 * 本层入参一律是上游已解析好的整数（起年、止年、事件条数、可视宽），不读 JSON、不引 java.time。
 */

/**
 * 时间轴几何输入。
 *
 * @property startYear 起始整数年（含）。
 * @property endYear 结束整数年（含）；小于 [startYear] 判非法，落 Failed，不做夹紧。
 * @property eventCount 事件条数（events[] 已解析后的整数计数）；负值判非法，零落 Empty。
 * @property widthPx 可视横向像素宽；非正数判非法。
 * @property nowMs 调用方下发的时刻戳（毫秒），本包不取系统钟、不做日期换算。
 */
data class AxisQuery(
    val startYear: Int,
    val endYear: Int,
    val eventCount: Int,
    val widthPx: Int,
    val nowMs: Long,
)

/**
 * 一个事件槽位的横向落点。
 *
 * @property index 槽位序号，0..eventCount-1。
 * @property xPx 横向像素坐标，夹紧在 0..widthPx。
 */
data class AxisSlot(
    val index: Int,
    val xPx: Int,
)

/**
 * 时间轴排布快照（不可变，外部只读）。
 *
 * @property startYear 入参起年（原值回显，未夹紧）。
 * @property endYear 入参止年（原值回显，未夹紧）。
 * @property eventCount 入参事件条数。
 * @property widthPx 入参可视宽。
 * @property spanYears 跨度年数 = endYear - startYear；零跨度时年像素宽按整屏计。
 * @property yearPxWidth 每年像素宽（整数除法；跨度为零时取整屏宽，先判零再除）。
 * @property tickStep 刻度间隔（年），从十进制候选步长中选取。
 * @property tickCount 刻度总数，受 [CpcaxisHost.MAX_TICKS] 上限约束（≤12）。
 * @property folded 是否折叠：事件密度高于每 8 像素 1 条即折叠。
 * @property slots 事件槽位落点表，按序号升序。
 */
data class AxisResult(
    val startYear: Int,
    val endYear: Int,
    val eventCount: Int,
    val widthPx: Int,
    val spanYears: Int,
    val yearPxWidth: Int,
    val tickStep: Int,
    val tickCount: Int,
    val folded: Boolean,
    val slots: List<AxisSlot>,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CpcaxisHost]。 */
sealed interface CpcaxisEvent {

    /** 按几何输入重算整条时间轴。 */
    data class Layout(val query: AxisQuery) : CpcaxisEvent

    /** 复位：清空槽位与结论，累计统计不清零。 */
    data object Reset : CpcaxisEvent
}

/** 处置标记：PLAIN 常规；FOLDED 密度过高已折叠；EMPTY 零事件；INVALID 入参非法。 */
enum class AxisMark {
    PLAIN,
    FOLDED,
    EMPTY,
    INVALID,
}

/**
 * 宿主四态（sealed，禁 null 兜底）：
 * [Ready] 常规排布；[Degraded] 事件过密已折叠；[Empty] 零事件；
 * [Failed] 年份倒置 / 宽非法 / 条数为负，携带可读原因码与时刻戳。
 */
sealed interface AxisStage {

    /** 常规排布，携带不可变快照。 */
    data class Ready(val result: AxisResult) : AxisStage

    /** 折叠降级，携带不可变快照。 */
    data class Degraded(val result: AxisResult) : AxisStage

    /** 零事件空态，无负载。 */
    data object Empty : AxisStage

    /** 非法入参；reason 为原因码，nowMs 为下发时刻戳。 */
    data class Failed(val reason: String, val nowMs: Long) : AxisStage
}
