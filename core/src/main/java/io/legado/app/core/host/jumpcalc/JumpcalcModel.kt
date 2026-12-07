package io.legado.app.core.host.jumpcalc

/**
 * 跳转目标计算层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：滑动条取值 0..1000 为全书千分位位置，换算成「章节号 + 章内千分偏移」；
 * 越界滑动条先钳位再换算，章节总数非法则拒收，不臆造章节。
 */

/**
 * 跳转目标只读快照。
 *
 * @property sliderRaw 入参原始滑动条值，未钳位。
 * @property slider 钳位后的滑动条值，0..1000。
 * @property targetChapter 目标章节号，1 起，不超过章节总数。
 * @property chapterOffset 章内千分偏移，0..999。
 * @property totalChapters 章节总数；非法输入时保留原值供回查。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class CalcState(
    val sliderRaw: Int,
    val slider: Int,
    val targetChapter: Int,
    val chapterOffset: Int,
    val totalChapters: Int,
    val reason: String,
)

/** 处置标记：OK 直出；CLAMPED 滑动条越界被钳位；INVALID 章节总数非法。 */
enum class CalcMark {

    OK,
    CLAMPED,
    INVALID,
}

/**
 * 跳转计算状态机输入事件封闭集合。
 *
 * 视觉层只把「滑动条落位 / 复位」翻译成这些事件；章节与偏移公式全部
 * 收口在 [JumpcalcHost]，外部不得就地换算。
 */
sealed interface CalcEvent {

    /** 按滑动条值与章节总数计算目标；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Compute(
        val slider: Int,
        val totalChapters: Int,
        val nowMs: Long,
    ) : CalcEvent

    /** 复位：回到无目标初始态；累计统计不清零。 */
    data object Reset : CalcEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CalcStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
