package io.legado.app.core.host.audiobar

/**
 * 配乐五段切换与播放条状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明事件与状态枚举，不引用其他 host 包。
 */

/** 五段配乐：部署 → 进军 → 交战 → 尾声 → 终曲。 */
enum class TrackStage {
    DEPLOY,
    MARCH,
    BATTLE,
    AFTER,
    FINALE,
}

/**
 * 播放条快照（不可变，外部只读）。
 *
 * @property stage 当前配乐段落。
 * @property playing 是否在播放。
 * @property progressMs 当前进度（恒 ≥ 0，且 ≤ durationMs）。
 * @property durationMs 曲目时长；0 表示尚未选轨。
 * @property ducked 是否被压低（BGM 闪避标志，不改播放态）。
 */
data class AudioState(
    val stage: TrackStage,
    val playing: Boolean,
    val progressMs: Long,
    val durationMs: Long,
    val ducked: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [AudioBarHost]。 */
sealed interface AudioEvent {
    /** 播放。 */
    data object Play : AudioEvent

    /** 暂停。 */
    data object Pause : AudioEvent

    /** 拖动进度；钳到 [0, durationMs]，越界计 clamped。 */
    data class Seek(val ms: Long) : AudioEvent

    /** 上报播放进度；越界 / 超时停在终态并计 finished。 */
    data class Progress(val ms: Long) : AudioEvent

    /** 切换段落：进度归零，保持播放状态。 */
    data class SetStage(val stage: TrackStage) : AudioEvent

    /** 闪避开关：只置标志，不改播放态。 */
    data class Duck(val on: Boolean) : AudioEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : AudioEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class AudioMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 进度越界被钳制。 */
    CLAMPED,

    /** 超时 / 无时长，落终态并暂停。 */
    FINISHED,

    /** 非法段落名 / 参数。 */
    INVALID,

    /** 闪避标志置位。 */
    DUCKED,

    /** 主动暂停。 */
    PAUSED,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 有进度钳制；
 * - [Empty] 未选轨；
 * - [Failed] 状态不变量被破坏。
 */
enum class AudioStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
