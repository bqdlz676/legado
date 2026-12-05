package io.legado.app.core.host.bookemboss

/**
 * 封面压印纯数据模型（为什么这样做：把印压深度、光源方向与高光 / 阴影偏置收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import，也不引用 core/host 其他子包）。
 */

/**
 * 压印规格（不可变，外部只读）。
 *
 * @property depthMm 印压深度（毫米），钳到 [0.1, 1.2]，越界计 clamped（判据①）；≤ 0 视为无压印计 flat（判据⑤）。
 * @property lightDeg 光源方向角（度），归一化到 [0, 360)，越界按取模回绕计 wrapped（判据②）。
 */
data class EmbossSpec(
    val depthMm: Float,
    val lightDeg: Float,
)

/**
 * 压印状态快照（不可变，外部只读）。
 *
 * @property spec 当前压印规格；未设深度时为 Empty（判据⑥）。
 * @property highlightOffset 高光偏置 = depth × cos(弧度) × 2，钳到 [-2.4, 2.4]（判据③④）。
 * @property shadowOffset 阴影偏置 = -highlightOffset，同区间钳制（判据③④）。
 */
data class EmbossState(
    val spec: EmbossSpec,
    val highlightOffset: Float,
    val shadowOffset: Float,
)

/** 事件封闭集合：压印侧发动作，钳制 / 回绕 / 无压印判定规则收口在 [BookembossHost]。 */
sealed interface BookembossEvent {

    /** 设印压深度（毫米）；越界钳到 [0.1, 1.2]，≤ 0 计 flat（判据①⑤）。 */
    data class SetDepth(val v: Float) : BookembossEvent

    /** 设光源方向角（度）；归一化到 [0, 360)，越界取模回绕计 wrapped（判据②）。 */
    data class SetLight(val deg: Float) : BookembossEvent

    /** 复位到未设深度态；累计统计不清零。 */
    data object Reset : BookembossEvent
}

/** 本包内收口标记：常规接受 / 深度或偏置钳制 / 角度回绕 / 无压印 / 空态或 Failed 拒入。 */
enum class BookembossMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 深度越界钳到 [0.1, 1.2]，或偏置越界钳到 [-2.4, 2.4]。 */
    CLAMPED,

    /** 光源角越界，按取模回绕到 [0, 360)。 */
    WRAPPED,

    /** 深度 ≤ 0，视为无压印。 */
    FLAT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / wrapped / flat）/ Empty（未设深度）/ Failed。 */
enum class BookembossStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
