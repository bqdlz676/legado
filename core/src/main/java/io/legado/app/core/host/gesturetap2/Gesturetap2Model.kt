package io.legado.app.core.host.gesturetap2

/**
 * 点按手势判定模型（纯 JVM 纯数据，不持有 MotionEvent / View / 平台类型）。
 * 本包独立声明判定类别、状态快照、事件封闭集合与标记，不引用其他 host 包。
 *
 * 判定口径（阈值全部由宿主入参，全程整数运算）：
 * - 偏移 = max(|dx|, |dy|)；偏移越过触控 slop 记误触；
 * - 未越 slop 且时长 ≥ 长按阈值记长按；否则记单击；
 * - 落点是否落在可点区域矩形内，只做整数边界比较；
 * - 时长非正、阈值为负一律落 Failed，不抛异常、不用 null 兜底。
 */

/** 点按判定类别。 */
enum class Tap2Decision {
    SINGLE_TAP,
    LONG_PRESS,
    ACCIDENTAL,
    NONE,
}

/**
 * 一次点按判定的不可变快照（外部只读）。
 *
 * @property decision 判定类别。
 * @property offsetPx 起止点最大偏移（px，恒 ≥ 0）。
 * @property durationMs 按下到抬起的时长（ms，恒 ≥ 0）。
 * @property insideRegion 落点是否在可点区域内。
 * @property reason 拒收或降级原因；正常通过为空串。
 */
data class Tap2State(
    val decision: Tap2Decision,
    val offsetPx: Int,
    val durationMs: Long,
    val insideRegion: Boolean,
    val reason: String,
)

/** 事件处置标记：PLAIN 单击；HOLD 长按；SLID 越 slop 误触；INVALID 非法入参。 */
enum class Tap2Mark {
    PLAIN,
    HOLD,
    SLID,
    INVALID,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Tap2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 状态机输入事件封闭集合。视觉层只把按下 / 抬起轨迹与可点区域翻译成这些事件；
 * 阈值与判定规则全部收口在 [Gesturetap2Host]，外部不得就地改判。
 */
sealed interface Tap2Event {

    /** 一次点按：按下 / 抬起坐标与时刻，外加可点区域矩形（px）。 */
    data class Press(
        val downX: Int,
        val downY: Int,
        val downMs: Long,
        val upX: Int,
        val upY: Int,
        val upMs: Long,
        val regionX: Int,
        val regionY: Int,
        val regionW: Int,
        val regionH: Int,
    ) : Tap2Event

    /** 复位：回到无样本初始态；累计统计不清零。 */
    data object Reset : Tap2Event
}
