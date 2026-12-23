package io.legado.app.core.host.inkwash

/**
 * 墨洗纯数据模型（为什么这样做：把水洗层数与墨渗度折算成氤氲度与漫漶标记的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨洗规格（不可变，外部只读）。
 *
 * @property washLayers 水洗层数；钳到 [1, 8]（判据①）。
 * @property inkSeepage 墨渗度（0~1），钳到 [0, 1]（判据②）。
 */
data class WashSpec(
    val washLayers: Int,
    val inkSeepage: Float,
)

/**
 * 墨洗状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨洗规格；未设层数时常数取下限、渗度 0（判据⑥ Empty 口径）。
 * @property diffusion 氤氲度，钳到 [0,1]（判据③）。
 * @property bled 墨渗度 > 0.9 时判漫漶（判据④）。
 */
data class WashState(
    val spec: WashSpec,
    val diffusion: Float,
    val bled: Boolean,
)

/** 事件封闭集合：墨洗侧发动作，氤氲折算与漫漶判定收口在 [InkwashHost]。 */
sealed interface InkwashEvent {

    /** 设水洗层数；越界钳到 [1,8]，连续同层同渗度幂等（判据①⑤）。 */
    data class SetLayers(val n: Int) : InkwashEvent

    /** 设墨渗度；越界钳到 [0,1]，连续同层同渗度幂等（判据②⑤）。 */
    data class SetSeepage(val s: Float) : InkwashEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : InkwashEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 漫漶 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkwashMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或渗度越界被钳回。 */
    CLAMPED,

    /** 渗度过高触发漫漶置位。 */
    BLED,

    /** 连续同层同渗度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bled）/ Empty（未设层数）/ Failed。 */
enum class InkwashStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
