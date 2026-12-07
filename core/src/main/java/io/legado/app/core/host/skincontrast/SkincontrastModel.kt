package io.legado.app.core.host.skincontrast

/**
 * 皮肤可读性纯数据模型（为什么这样做：把前景/背景色的 WCAG 对比评估收口成不可变快照；
 * 适用条件：纯 JVM 调度层，只做相对亮度与对比比算术，不碰 Compose，四包互不 import）。
 */

/**
 * 一次可读性评估入参（不可变，外部只读）。
 *
 * @property fg 前景打包色 0xRRGGBB。
 * @property bg 背景打包色 0xRRGGBB。
 * @property threshold 通过门槛对比比，合法区间 [1, 21]。
 * @property nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟。
 */
data class ContrastSpec(
    val fg: Int,
    val bg: Int,
    val threshold: Float,
    val nowMs: Long,
)

/** 未达标时的方向建议：无需建议 / 前景加深 / 前景提亮。 */
enum class Suggestion {

    /** 已达标或亮度相当，无方向建议。 */
    NONE,

    /** 前景偏亮，需要加深。 */
    DEEPEN,

    /** 前景偏暗，需要提亮。 */
    LIGHTEN,
}

/**
 * 一次可读性评估结果（不可变，外部只读）。
 *
 * @property ratio 对比比，区间 [1, 21]。
 * @property passes 是否达到门槛。
 * @property suggestion 未达标时的方向建议。
 * @property fgLuminance 前景相对亮度，区间 [0, 1]。
 * @property bgLuminance 背景相对亮度，区间 [0, 1]。
 */
data class ContrastEntry(
    val ratio: Float,
    val passes: Boolean,
    val suggestion: Suggestion,
    val fgLuminance: Float,
    val bgLuminance: Float,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property entries 已被接受的评估结果序列，按发生顺序排列。
 * @property evaluated 成功收口的评估次数；0 表示尚无评估（Empty 判据⑥）。
 */
data class ContrastState(
    val entries: List<ContrastEntry>,
    val evaluated: Int,
)

/** 事件封闭集合：壳层只发事件，亮度与建议规则收口在 [SkincontrastHost]。 */
sealed interface ContrastEvent {

    /** 提交一次前景/背景可读性评估；门槛越界钳回 [1, 21]，色值非法拒入。 */
    data class Evaluate(val fg: Int, val bg: Int, val threshold: Float, val nowMs: Long) : ContrastEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : ContrastEvent
}

/** 本包内收口标记：常规接受 / 门槛越界钳制 / 拒入。 */
enum class ContrastMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 门槛越界被钳回 [1, 21]。 */
    THRESHOLD_CLAMPED,

    /** 打包色值非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（门槛发生过钳制）/ Empty（尚无评估）/ Failed。 */
enum class ContrastStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
