package io.legado.app.core.host.inksplash

/**
 * 墨溅纯数据模型（为什么这样做：把笔尖落纸时四散的墨点清单与扩散角收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 单个墨点（不可变，外部只读）。
 *
 * @property radiusMm 墨点半径（毫米），= 0.3 + power × roughness × 1.2，钳到 [0.3, 1.5]（判据③）。
 * @property angleDeg 墨点方位角（度），从 0 起均匀分布到 spreadDeg（判据④）。
 */
data class Splotch(
    val radiusMm: Float,
    val angleDeg: Float,
)

/**
 * 墨溅状态快照（不可变，外部只读）。
 *
 * @property splotches 当前溅射墨点清单；未落笔时为空（判据⑥ Empty）。
 * @property spreadDeg 扩散角（度），= 30 + power × 90，钳到 [30, 120]（判据④）。
 */
data class InksplashState(
    val splotches: List<Splotch>,
    val spreadDeg: Float,
)

/** 事件封闭集合：落笔溅射 / 复位；钳制、幂等与墨点生成规则收口在 [InksplashHost]。 */
sealed interface InksplashEvent {

    /** 落笔溅射；power 与 roughness 各钳到 [0, 1]，越界计 clamped（判据①）。 */
    data class Splash(val power: Float, val roughness: Float) : InksplashEvent

    /** 复位到未落笔态；累计统计不清零。 */
    data object Reset : InksplashEvent
}

/** 本包内收口标记：常规接受 / 输入钳制 / 连续相同幂等 / 空态或 Failed 拒入 / 非法输入。 */
enum class InksplashMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** power 或 roughness 越界被钳回 [0, 1]。 */
    CLAMPED,

    /** 连续相同 power + roughness，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped）/ Empty（未落笔）/ Failed。 */
enum class InksplashStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
