package io.legado.app.core.host.inkwashsky

/**
 * 水墨天幕纯数据模型（东方美学·水墨晕染；状态收口在不可变快照，不持有 UI / 平台类型）。
 *
 * 为什么这样做：阅读页顶部的天光随墨浓度与相位变化，必须可按事件序列回放——迁移器
 * 只接收事件、产出快照；适用条件：纯 JVM 单测、无墙钟（相位由事件增量推进）、不引用其他 host 包。
 */

/**
 * 单层天幕（不可变，外部只读）。
 *
 * @property depth 层深序号；重复 depth 保留最先出现者（判据①）。
 * @property ink 墨浓度，钳到 [0,1]（判据②）。
 * @property speed 晕染速度，钳到 [0,2]（判据②）。
 */
data class SkyLayer(
    val depth: Int,
    val ink: Float,
    val speed: Float,
)

/**
 * 天幕状态快照（不可变，外部只读）。
 *
 * @property layers 去重归一后的天幕层。
 * @property phaseMs 动画相位毫秒，回绕到 [0, 60_000)（判据③）。
 * @property tint 天光色调，钳到 [0,1]（判据⑤）。
 */
data class SkyState(
    val layers: List<SkyLayer>,
    val phaseMs: Long,
    val tint: Float,
)

/** 事件封闭集合：天幕侧发动作，归一与相位规则收口在 [InkwashedSkyHost]。 */
sealed interface InkwashedSkyEvent {
    /** 上天幕层；重复 depth 去重、ink / speed 钳制（判据①②）。 */
    data class DataReady(val layers: List<SkyLayer>) : InkwashedSkyEvent

    /** 推进相位；deltaMs ≤0 被拒（判据③④）。 */
    data class Advance(val deltaMs: Long) : InkwashedSkyEvent

    /** 设天光色调；越界钳制（判据⑤）。 */
    data class SetTint(val tint: Float) : InkwashedSkyEvent

    /** 复位到无层态。 */
    data object Reset : InkwashedSkyEvent
}

/** 本包内收口标记：常规接受 / 深度去重 / 数值钳制 / 空态拒入 / 空层仍推进。 */
enum class InkwashedSkyMark {
    PLAIN,
    DEDUPED,
    CLAMPED,
    REJECTED,
    ADVANCING,
}

/** 宿主四态：Ready / Degraded（有 deduped / clamped / rejected）/ Empty（无层）/ Failed。 */
enum class InkwashedSkyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
