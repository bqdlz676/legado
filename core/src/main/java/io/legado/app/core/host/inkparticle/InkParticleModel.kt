package io.legado.app.core.host.inkparticle

/**
 * 墨爆粒子纯数据模型（东方美学·墨爆粒子；数值保守，省电不糊屏）。
 *
 * 本包把帧率分档预算、超预算丢弃、画质系数、帧界清理、丢包率自动降档收口在纯 JVM
 * 状态快照；不持有 UI / 平台类型，独立声明事件、标记与状态枚举，不引用其他 host 包。
 * 帧时间由事件携带（[Frame.fps]），Host 不取系统时钟。
 */

/** 三段画质（判据③）：LOW 系数 0.5 / MID 0.75 / HIGH 1.0。 */
enum class InkQuality {
    /** 低画质，系数 0.5（最省电）。 */
    LOW,

    /** 中画质，系数 0.75（默认兜底档）。 */
    MID,

    /** 高画质，系数 1.0。 */
    HIGH,
}

/** 帧率分档（判据①）：≥55 满预算 / 30–55 七成 / <30 四成。 */
enum class InkFpsTier {
    /** 高帧档：fps ≥ 55，预算系数 1.0。 */
    HIGH_FPS,

    /** 中帧档：30 ≤ fps < 55，预算系数 0.7。 */
    MID_FPS,

    /** 低帧档：fps < 30，预算系数 0.4。 */
    LOW_FPS,
}

/**
 * 粒子预算快照（不可变，外部只读）。
 *
 * @property target 满帧目标粒子数，默认 600（保守口径，接线侧不应在外部另立数值）。
 * @property current 本帧已用粒子数；帧界归 0，跨帧不清零的是 [InkState.emitted]。
 * @property quality 当前画质名（LOW / MID / HIGH），与 [InkQuality.name] 逐字一致。
 */
data class ParticleBudget(
    val target: Int,
    val current: Int,
    val quality: String,
)

/**
 * 墨爆粒子状态快照（不可变，外部只读）。
 *
 * @property budget 当前帧预算与已用量。
 * @property emitted 跨帧累计已发射粒子，帧界不清零（判据④）。
 * @property dropped 跨帧累计被丢弃粒子，帧界不清零。
 * @property fps 最近一帧携带的帧率；未开始帧为 0。
 */
data class InkState(
    val budget: ParticleBudget,
    val emitted: Int,
    val dropped: Int,
    val fps: Float,
)

/** 事件封闭集合：粒子侧发动作，预算与丢弃规则收口在 [InkParticleHost]。 */
sealed interface InkParticleEvent {
    /** 帧界事件：携带本帧 fps；收到后上一帧用量 current 归 0（判据④）。 */
    data class Frame(val fps: Float) : InkParticleEvent

    /** 申请发射 count 颗粒子；超出剩余预算的部分丢弃并累加 dropped（判据②）。 */
    data class Burst(val count: Int) : InkParticleEvent

    /** 设画质；非法值回落 MID 并计 invalid（判据③）。 */
    data class SetQuality(val quality: String) : InkParticleEvent

    /** 复位到未开始帧态。 */
    data object Reset : InkParticleEvent
}

/** 本包内收口标记：常规接受 / 非法画质 / 超预算丢弃 / 自动降档 / 帧率档位切换 / 空态拒入。 */
enum class InkMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 画质名解析失败，回落 MID。 */
    INVALID,

    /** 超剩余预算，部分粒子被丢弃。 */
    DROPPED,

    /** 丢包率超阈值，画质自动降一档。 */
    AUTO_DOWN,

    /** 帧率跨档切换，预算系数随之变化。 */
    TIER_SWITCH,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有降档或丢弃）/ Empty（未开始帧）/ Failed（携带 reason）。 */
enum class InkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
