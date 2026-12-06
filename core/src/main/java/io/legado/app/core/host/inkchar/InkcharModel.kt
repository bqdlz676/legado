package io.legado.app.core.host.inkchar

/**
 * 墨焦纯数据模型（为什么这样做：把焦痕面积占比与墨焦度折算的残意、脏污状态
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨焦规格（不可变，外部只读）。
 *
 * @property scorchAreaRatio 焦痕面积占比，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property inkScorch 墨焦度，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class CharSpec(
    val scorchAreaRatio: Float,
    val inkScorch: Float,
)

/**
 * 墨焦状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨焦规格。
 * @property remnant 残意 = min(1, scorchAreaRatio × 0.6 + inkScorch × 0.4)，钳到 [0, 1]（判据③）。
 * @property smudged 面积占比 > 0.75 且墨焦度 > 0.75 时为 true，计 smudged（判据④）。
 */
data class CharState(
    val spec: CharSpec,
    val remnant: Float,
    val smudged: Boolean,
)

/** 事件封闭集合：纸面侧发动作，面积 / 墨焦度钳制与脏污判定规则收口在 [InkcharHost]。 */
sealed interface InkcharEvent {

    /** 设焦痕面积占比；钳到 [0, 1]，越界计 clamped（判据①⑤）。 */
    data class SetArea(val a: Float) : InkcharEvent

    /** 设墨焦度；钳到 [0, 1]，越界计 clamped（判据②⑤）。 */
    data class SetScorch(val s: Float) : InkcharEvent

    /** 复位到未设面积态；累计统计不清零。 */
    data object Reset : InkcharEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 脏污 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkcharMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 面积占比或墨焦度越界被钳回区间。 */
    CLAMPED,

    /** 面积与墨焦度同时偏高，字迹脏污。 */
    SMUDGED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / smudged）/ Empty（未设面积）/ Failed。 */
enum class InkcharStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
