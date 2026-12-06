package io.legado.app.core.host.sfxqueue

/**
 * 音效触发队列状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的枚举与状态，不引用 overlaystack / hapticplan 两包（siblingFree）。
 */

/** 音效清单 13 项，条目与音效清单一一对应；未知来源以 null 进入事件，由 Host 丢弃。 */
enum class SfxKind {
    PAGE_TURN,
    OPEN_BOOK,
    CLOSE_BOOK,
    BUBBLE_POP,
    MAP_PIN,
    SLIDE,
    TAP,
    LONG_PRESS,
    CONFIRM,
    CANCEL,
    ERROR,
    SUCCESS,
    FINALE,
}

/**
 * 一条待播 / 在播请求。
 *
 * @property kind 音效种类；非空才会入队。
 * @property atMs 事件携带的到达时刻（毫秒）；节流比较只认这个字段，不读系统时钟。
 * @property priority 优先级，取值表见 [SfxQueueHost] companion。
 */
data class SfxRequest(
    val kind: SfxKind,
    val atMs: Long,
    val priority: Int,
)

/**
 * 队列快照（不可变，外部只读）。
 *
 * @property queue 待播队列，队首即下一条要播的。
 * @property playing 当前正在播放的请求；null 表示空闲。
 * @property muted 静音开关；静音期间新请求不入队。
 */
data class SfxState(
    val queue: List<SfxRequest>,
    val playing: SfxRequest?,
    val muted: Boolean,
)

/** 事件封闭集合：上层发动作，迁移规则收口在 [SfxQueueHost]。 */
sealed interface SfxEvent {
    /** 请求播放一种音效；kind 为 null 表示来源未登记的未知种类。 */
    data class Enqueue(val kind: SfxKind?, val atMs: Long) : SfxEvent

    /** 时钟推进；nowMs 由事件携带，Host 不读取系统时钟。 */
    data class Tick(val nowMs: Long) : SfxEvent

    /** 静音开关切换；切回 false 后恢复接收。 */
    data class SetMuted(val muted: Boolean) : SfxEvent

    /** 数据源显式报错，携带原因，落 Failed。 */
    data class DataMissing(val reason: String) : SfxEvent

    /** 复位：清空队列与在播项，回空闲。 */
    data object Reset : SfxEvent
}

/** 最近一次事件的处置标记。 */
enum class SfxMark {
    /** 常规入队 / 推进。 */
    PLAIN,

    /** 120ms 内同类重复，被节流保留先到。 */
    THROTTLED,

    /** 队列超限被逐出。 */
    DROPPED,

    /** 静音期被压制，不入队。 */
    SUPPRESSED,

    /** 播放超时被截断。 */
    CLIPPED,

    /** 未知种类被丢弃。 */
    UNKNOWN,

    /** 非法 / 空态不动作。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有未知种类被丢弃）/ Empty（队列空且无在播）/ Failed（携带 reason）。 */
enum class SfxStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
