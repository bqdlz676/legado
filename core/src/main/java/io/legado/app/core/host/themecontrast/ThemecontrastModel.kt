package io.legado.app.core.host.themecontrast

/**
 * 墨金可读性对比度纯数据模型（为什么这样做：把前景 / 背景色的可读性评估收口成
 * 不可变快照，对比度按相对亮度公式放大到 0–2100 定点整数；适用条件：纯 JVM
 * 调度层，不做渲染、不取平台类型，四包互不 import）。
 */

/**
 * 一次对比度评估入参（不可变，外部只读）。
 *
 * @property fg 前景打包 RGB 0xRRGGBB。
 * @property bg 背景打包 RGB 0xRRGGBB。
 * @property threshold 通过门槛，单位同对比度（0–2100），越界钳回 [100, 2100]。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 */
data class TcSpec(
    val fg: Int,
    val bg: Int,
    val threshold: Int,
    val nowMs: Long,
)

/** 未达标时的方向建议：无需建议 / 前景提亮 / 前景加深。 */
enum class TcSuggestion {

    /** 已达标或亮度相当，无方向建议。 */
    NONE,

    /** 前景偏暗，需要提亮。 */
    LIGHTEN_FG,

    /** 前景偏亮，需要加深。 */
    DEEPEN_FG,
}

/**
 * 一次对比度评估结果（不可变，外部只读）。
 *
 * @property ratio100 对比比放大百倍后的整数，区间 [100, 2100]（1.00–21.00）。
 * @property passes 是否达到门槛。
 * @property suggestion 未达标时的方向建议。
 * @property fgLuma 前景相对亮度千分比，区间 [0, 1000]。
 * @property bgLuma 背景相对亮度千分比，区间 [0, 1000]。
 */
data class TcEntry(
    val ratio100: Int,
    val passes: Boolean,
    val suggestion: TcSuggestion,
    val fgLuma: Int,
    val bgLuma: Int,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已被接受的评估结果序列，按发生顺序排列。
 * @property evaluated 成功收口的评估次数；0 表示尚无评估（Empty 判据⑥）。
 */
data class TcState(
    val entries: List<TcEntry>,
    val evaluated: Int,
)

/** 事件封闭集合：壳层只发事件，亮度 / 对比规则收口在 [ThemecontrastHost]。 */
sealed interface TcEvent {

    /** 提交一次前景 / 背景可读性评估；门槛越界钳回 [100, 2100]，色值非法拒入。 */
    data class Contrast(val fg: Int, val bg: Int, val threshold: Int, val nowMs: Long) : TcEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : TcEvent
}

/** 本包内收口标记：常规接受 / 门槛越界钳制 / 拒入。 */
enum class TcMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 门槛越界被钳回 [100, 2100]。 */
    THRESHOLD_CLAMPED,

    /** 打包色值非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（门槛钳制过）/ Empty（尚无评估）/ Failed。 */
enum class TcStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
