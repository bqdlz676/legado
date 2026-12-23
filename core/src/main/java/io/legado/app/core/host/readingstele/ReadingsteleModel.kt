package io.legado.app.core.host.readingstele

/**
 * 阅读碑座纯数据模型（为什么这样做：把碑高与倾角归一后的稳定性、是否需加托架判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 碑座规格（不可变，外部只读）。
 *
 * @property steleHeightMm 碑高 mm，钳到 [300, 2000]（判据①）。
 * @property tiltDeg 倾角度，钳到 [0, 45]（判据②）。
 */
data class SteleSpec(
    val steleHeightMm: Float,
    val tiltDeg: Float,
)

/**
 * 碑座状态快照（不可变，外部只读）。
 *
 * @property spec 当前碑座规格；未设碑高时碑高取下限、倾角取 0（判据⑥ Empty）。
 * @property stability 稳定性归一值，钳到 [0, 1]（判据③）。
 * @property needCradle 是否需加托架；stability < 0.4 为 true（判据④）。
 */
data class SteleState(
    val spec: SteleSpec,
    val stability: Float,
    val needCradle: Boolean,
)

/** 事件封闭集合：碑帖侧发动作，碑座规则收口在 [ReadingsteleHost]。 */
sealed interface ReadingsteleEvent {

    /** 设碑高；越界钳到 [300, 2000]，同高同角幂等（判据①⑤）。 */
    data class SetHeight(val mm: Float) : ReadingsteleEvent

    /** 设倾角；越界钳到 [0, 45]，同高同角幂等（判据②⑤）。 */
    data class SetTilt(val deg: Float) : ReadingsteleEvent

    /** 复位到无碑高态；累计统计不清零。 */
    data object Reset : ReadingsteleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需托架 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadingsteleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 碑高或倾角越界被钳回。 */
    CLAMPED,

    /** 稳定性低于阈值，已判需加托架。 */
    NEED_CRADLE,

    /** 连续同高同角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needCradle）/ Empty（未设碑高）/ Failed。 */
enum class ReadingsteleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
