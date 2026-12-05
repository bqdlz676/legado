package io.legado.app.core.host.bookplateframe

/**
 * 藏书票边框纯数据模型（为什么这样做：把画幅尺寸、内边距与长宽比收口成不可变快照，
 * 边框四角花纹位的换算规则留在 Host 迁移器内；适用条件：纯 JVM 调度层，
 * 三包互不 import，不持有任何平台 / Compose / UI 类型，也不读系统时钟）。
 */

/**
 * 画幅规格快照（不可变，外部只读）。
 *
 * @property widthMm 画幅宽度（毫米）；未设尺寸时为 0。
 * @property heightMm 画幅高度（毫米）；未设尺寸时为 0。
 * @property innerPadMm 内边距（毫米），钳到 [2, min(宽,高)/4]（判据②⑤）。
 */
data class FrameSpec(
    val widthMm: Float,
    val heightMm: Float,
    val innerPadMm: Float,
)

/**
 * 书票框状态快照（不可变，外部只读）。
 *
 * @property spec 当前画幅规格；未设尺寸时长宽与内边距均为 0。
 * @property aspect 长宽比，钳到 [0.25, 4]；画幅非法时恒为 0（判据①③）。
 * @property valid 画幅可用；极端长宽比（<0.5 或 >2）时为 false（判据④）。
 */
data class FrameState(
    val spec: FrameSpec,
    val aspect: Float,
    val valid: Boolean,
)

/** 事件封闭集合：视觉侧只发事件，钳制 / 极端判定 / 重钳规则收口在 [BookplateframeHost]。 */
sealed interface BookplateframeEvent {

    /** 设定画幅宽高；长宽比钳制、极端比判否、内边距按新上限重钳（判据③④⑤）。 */
    data class SetSize(val widthMm: Float, val heightMm: Float) : BookplateframeEvent

    /** 设定内边距；画幅未设或非法时被拒（判据①②）。 */
    data class SetPad(val padMm: Float) : BookplateframeEvent

    /** 复位到未设画幅快照；累计统计不清零。 */
    data object Reset : BookplateframeEvent
}

/** 本包内收口标记：常规接受 / 长宽比钳制 / 极端长宽比 / 尺寸变化后内边距重钳 / 非法输入拒入。 */
enum class BookplateframeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 长宽比越出 [0.25,4] 被钳回。 */
    CLAMPED,

    /** 长宽比落在 (0.5, 2) 之外，画幅判否。 */
    EXTREME,

    /** 尺寸变化后既有内边距按新上限重新钳制。 */
    RECLAMPED,

    /** 画幅非法时改内边距，或非有限尺寸被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / extreme / reclamped）/ Empty（未设尺寸）/ Failed。 */
enum class BookplateframeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
