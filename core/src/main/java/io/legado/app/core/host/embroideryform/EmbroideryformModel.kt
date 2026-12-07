package io.legado.app.core.host.embroideryform

/**
 * 绣地形制配比模型：绣面长宽、针距、绣线粗细推针数、需线总长与绣面面积，纯 JVM 纯数值。
 *
 * 为什么统一用毫米：刺绣用料核算按毫米分度最稳，用厘米会让细针距出现小数丢格；
 * 全部运算在 Double 上完成，针数另转 Long，避免 Int 在大绣面时溢出。
 */

/** 配比归因：READY 正常；GROUND_ZERO 绣面边长为零；SPACING_ZERO 针距为零（会除零，先行拦截）；
 *  THREAD_INVALID 线粗非正；NAN_INPUT 入参含 NaN 或无穷；INVALID 其余非法。 */
enum class FormReason {
    READY,
    GROUND_ZERO,
    SPACING_ZERO,
    THREAD_INVALID,
    NAN_INPUT,
    INVALID,
}

/**
 * 绣地形制结论（字段全部非空，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落绣地。
 * @property widthMm 绣面长（毫米，入参原值）。
 * @property heightMm 绣面宽（毫米，入参原值）。
 * @property spacingMm 针距（毫米，入参原值）。
 * @property threadMm 绣线直径（毫米，入参原值）。
 * @property areaMm2 绣面面积（平方毫米）= 长 × 宽；非法入参记 0。
 * @property cols 沿长边落针格点数 = floor(长 / 针距) + 1。
 * @property rows 沿宽边落针格点数 = floor(宽 / 针距) + 1。
 * @property stitchCount 针数 = 长边格点 × 宽边格点；非法入参记 0。
 * @property threadLengthMm 需线总长 = 针数 ×（针距 + 线粗）；非法入参记 0。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val widthMm: Double,
    val heightMm: Double,
    val spacingMm: Double,
    val threadMm: Double,
    val areaMm2: Double,
    val cols: Long,
    val rows: Long,
    val stitchCount: Long,
    val threadLengthMm: Double,
)

/** 事件封闭集合：壳层发动作，形制规则收口在 [EmbroideryformHost]。 */
sealed interface FormEvent {

    /** 按绣面长宽、针距、线粗核算；非正、零、NaN 分别落对应空态或失败态。 */
    data class Inspect(
        val widthMm: Double,
        val heightMm: Double,
        val spacingMm: Double,
        val threadMm: Double,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空形制结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记与归因同构，便于观测打点直接枚举取值。 */
enum class FormMark {
    READY,
    GROUND_ZERO,
    SPACING_ZERO,
    THREAD_INVALID,
    NAN_INPUT,
    INVALID,
}

/** 宿主显式三态：Ready 正常；Empty 绣地或针距零值；Failed 入参非法或非数。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
