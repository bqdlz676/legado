package io.legado.app.core.host.bookcorner

/**
 * 书角折页纯数据模型（为什么这样做：把折角角度与标记状态的归一结果收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 折角规格（不可变，外部只读）。
 *
 * @property angleDeg 翻折角度，钳到 [0, 180]；180 为完全翻折（判据①②）。
 * @property marked 是否带标记；角度归 0 时一律回落 false（判据④）。
 */
data class CornerSpec(
    val angleDeg: Float,
    val marked: Boolean,
)

/**
 * 书角状态快照（不可变，外部只读）。
 *
 * @property spec 当前折角规格；无书况时角度恒 0、marked 为 false（判据③）。
 * @property foldable 当前是否可翻折；无书况信息时为 false（判据③）。
 */
data class CornerState(
    val spec: CornerSpec,
    val foldable: Boolean,
)

/** 事件封闭集合：封面侧发动作，折角规则收口在 [BookcornerHost]。 */
sealed interface BookcornerEvent {

    /** 设折角角度；越界钳到 [0, 180]，连续相同角度幂等（判据①⑤）。 */
    data class SetAngle(val deg: Float) : BookcornerEvent

    /** 设标记状态；已标记强制 180，角度 0 时标记回落（判据②④）。 */
    data class SetMarked(val flag: Boolean) : BookcornerEvent

    /** 复位到无书况态；累计统计不清零。 */
    data object Reset : BookcornerEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 标记强制满折 / 角度归零清标记 / 同角幂等 / 拒入 / 非有限输入进 Failed。 */
enum class BookcornerMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 角度越界被钳回。 */
    CLAMPED,

    /** 已标记，角度强制 180。 */
    FORCED,

    /** 角度为 0，标记回落 false。 */
    CLEARED,

    /** 连续相同角度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / forced / cleared）/ Empty（无书况）/ Failed。 */
enum class BookcornerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
