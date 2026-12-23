package io.legado.app.core.host.themeblank

/**
 * 主题空态兜底纯数据模型（为什么这样做：把主题为空 / 色值非法 / 对比度不足三种
 * 空态各自的文案键与兜底配色收口成不可变快照；适用条件：纯 JVM 调度层，不做
 * 渲染、不取平台类型，四包互不 import）。
 */

/** 空态成因：主题为空 / 色值非法 / 对比度不足。 */
enum class BkReason {

    /** 一套主题尚未给出任何色位。 */
    THEME_EMPTY,

    /** 出现打包越界或通道非法的色值。 */
    ILLEGAL_COLOR,

    /** 前景背景对比达不到可读门槛。 */
    LOW_CONTRAST,
}

/**
 * 一次空态兜底结果（不可变，外部只读）。
 *
 * @property reason 触发本次兜底的空态成因。
 * @property copyKey 文案键，供壳层接 i18n 取展示文案。
 * @property fallbackFg 兜底前景打包 RGB 0xRRGGBB。
 * @property fallbackBg 兜底背景打包 RGB 0xRRGGBB。
 */
data class BkEntry(
    val reason: BkReason,
    val copyKey: String,
    val fallbackFg: Int,
    val fallbackBg: Int,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已被接受的空态兜底序列，按发生顺序排列。
 * @property blanked 成功收口的兜底次数；0 表示尚无兜底（Empty 判据⑥）。
 */
data class BkState(
    val entries: List<BkEntry>,
    val blanked: Int,
)

/** 事件封闭集合：壳层只发事件，兜底文案与配色收口在 [ThemeblankHost]。 */
sealed interface BkEvent {

    /** 上报一种空态；宿主回查对应文案键与兜底配色。 */
    data class Blank(val reason: BkReason, val nowMs: Long) : BkEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : BkEvent
}

/** 本包内收口标记：常规接受 / 拒入。 */
enum class BkMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 时刻非法或 Failed 态下被挡回。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（对比不足兜底）/ Empty（主题为空）/ Failed（色值非法）。 */
enum class BkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
