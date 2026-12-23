package io.legado.app.core.host.readingverge

/**
 * 页边批注栏下沿边缘标记纯数据模型（为什么这样做：把批注数、页高与标记密度 / 溢出态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import，也不引用 core/host 其他子包）。
 */

/**
 * 边缘标记规格（不可变，外部只读）。
 *
 * @property noteCount 批注数量；≤ 0 不画边缘标记，落 Empty（判据①⑥）。
 * @property pageHeightDp 页面高度（dp），钳到 [320, 1200]，越界计 clamped（判据②）。
 */
data class VergeSpec(
    val noteCount: Int,
    val pageHeightDp: Float,
)

/**
 * 边缘标记状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；无批注时为 Empty（判据⑥）。
 * @property tickDensity 标记密度 = min(1, noteCount×8/pageHeight)，钳到 [0, 1]（判据③）。
 * @property overflow 批注占用高度 > 页高时为 true，计 overflow（判据④）。
 */
data class VergeState(
    val spec: VergeSpec,
    val tickDensity: Float,
    val overflow: Boolean,
)

/** 事件封闭集合：边缘标记发动作，高度钳制 / 溢出判定规则收口在 [ReadingvergeHost]。 */
sealed interface ReadingvergeEvent {

    /** 批注数量就绪；≤ 0 不画边缘标记（判据①⑥）。 */
    data class DataReady(val count: Int) : ReadingvergeEvent

    /** 设页面高度（dp）；越界钳到 [320, 1200]（判据②）。 */
    data class SetPageHeight(val h: Float) : ReadingvergeEvent

    /** 复位到无批注态；累计统计不清零。 */
    data object Reset : ReadingvergeEvent
}

/** 本包内收口标记：常规接受 / 高度钳制 / 拒入 / 标记溢出 / 同值幂等。 */
enum class ReadingvergeMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    OVERFLOW,
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / overflow）/ Empty（无批注）/ Failed。 */
enum class ReadingvergeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
