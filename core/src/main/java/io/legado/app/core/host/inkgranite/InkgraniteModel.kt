package io.legado.app.core.host.inkgranite

/**
 * 墨岩纯数据模型（为什么这样做：把岩层纹数与墨皴密度归一后的厚重、壅塞判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨岩规格（不可变，外部只读）。
 *
 * @property stratumCount 岩层纹数，钳到 [1, 12]（判据①）。
 * @property inkTextureDensity 墨皴密度，钳到 [0, 1]（判据②）。
 */
data class GraniteSpec(
    val stratumCount: Int,
    val inkTextureDensity: Float,
)

/**
 * 墨岩状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨岩规格；未设岩层时纹数取下限、密度取下限（判据⑥ Empty）。
 * @property weight 厚重归一值，钳到 [0, 1]（判据③）。
 * @property clogged 是否壅塞；密度 > 0.9 为 true（判据④）。
 */
data class GraniteState(
    val spec: GraniteSpec,
    val weight: Float,
    val clogged: Boolean,
)

/** 事件封闭集合：排版侧发动作，墨岩规则收口在 [InkgraniteHost]。 */
sealed interface InkgraniteEvent {

    /** 设岩层纹数；越界钳到 [1, 12]，同层同密幂等（判据①⑤）。 */
    data class SetStrata(val n: Int) : InkgraniteEvent

    /** 设墨皴密度；越界钳到 [0, 1]，同层同密幂等（判据②⑤）。 */
    data class SetDensity(val d: Float) : InkgraniteEvent

    /** 复位到无岩层态；累计统计不清零。 */
    data object Reset : InkgraniteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 壅塞 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkgraniteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纹数或密度越界被钳回。 */
    CLAMPED,

    /** 密度高于阈值，墨皴壅塞。 */
    CLOGGED,

    /** 连续同层同密，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / clogged）/ Empty（未设岩层）/ Failed。 */
enum class InkgraniteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
