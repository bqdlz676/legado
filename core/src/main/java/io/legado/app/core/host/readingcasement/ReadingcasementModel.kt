package io.legado.app.core.host.readingcasement

/**
 * 阅读窗扇纯数据模型（为什么这样做：把扇宽与开启角归一后的通风、逆光判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 窗扇规格（不可变，外部只读）。
 *
 * @property sashWidthDp 扇宽（dp），钳到 [300, 1200]（判据①）。
 * @property openAngleDeg 开启角（度），钳到 [0, 90]（判据②）。
 */
data class CasementSpec(
    val sashWidthDp: Float,
    val openAngleDeg: Float,
)

/**
 * 窗扇状态快照（不可变，外部只读）。
 *
 * @property spec 当前窗扇规格；未设扇宽时扇宽取下限、角度取下限（判据⑥ Empty）。
 * @property ventilation 通风归一值，钳到 [0, 1]（判据③）。
 * @property backlit 是否逆光；角度 < 15 为 true（判据④）。
 */
data class CasementState(
    val spec: CasementSpec,
    val ventilation: Float,
    val backlit: Boolean,
)

/** 事件封闭集合：排版侧发动作，窗扇规则收口在 [ReadingcasementHost]。 */
sealed interface ReadingcasementEvent {

    /** 设扇宽；越界钳到 [300, 1200]，同宽同角幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ReadingcasementEvent

    /** 设开启角；越界钳到 [0, 90]，同宽同角幂等（判据②⑤）。 */
    data class SetAngle(val a: Float) : ReadingcasementEvent

    /** 复位到无扇宽态；累计统计不清零。 */
    data object Reset : ReadingcasementEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 逆光 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadingcasementMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 扇宽或角度越界被钳回。 */
    CLAMPED,

    /** 开启角低于阈值，窗户逆光。 */
    BACKLIT,

    /** 连续同宽同角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / backlit）/ Empty（未设扇宽）/ Failed。 */
enum class ReadingcasementStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
