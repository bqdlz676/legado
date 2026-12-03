package io.legado.app.ui.font

/**
 * 字体预览行高与基线度量状态机 · 状态 / 事件 / 拒绝原因契约（WB243，纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明 sealed 状态、事件、拒绝原因码与度量结果数据模型；
 * 行框高、上伸下延量、基线位置、行间距的纯规则收口在 [PreviewMetricCalculator] 的 reduce 内，
 * 本层不持有可变状态、不接平台类型、不读全局配置、不做 sp→px 换算。
 *
 * 度量口径（全部以字号为 1 倍字身，比值纯数，不落地像素）：
 *  - 上伸量 = 字号 × 上伸比例；下延量 = 字号 × 下延比例；
 *  - 字形行高 = 上伸量 + 下延量；行框高 = 字号 × 行距倍数；
 *  - 行间距（leading）= 行框高 − 字形行高，上下各分一半；
 *  - 基线距行框顶 = 上半 leading + 上伸量。
 *
 * 边界口径：六类非法入参各落一枚显式拒绝分支，携带结构化原因与原始入参快照；
 * 不存在 `null` 兜底、不存在静默降级、不存在空白成功态。
 */

/**
 * 单次预览度量输入快照（不可变）。
 *
 * @param fontSizeSp 预览字号（sp，相对字身基准；本件不做 sp→px 换算）。
 * @param ascentRatio 上伸比例（相对字号；基线向上到字形顶的占比，非负）。
 * @param descentRatio 下延比例（相对字号；基线向下到字形底的占比，非负）。
 * @param lineSpacingRatio 行距倍数（1.0 = 行框与字身等高；小于 1 属非法）。
 */
data class PreviewMetricInput(
    val fontSizeSp: Float,
    val ascentRatio: Float,
    val descentRatio: Float,
    val lineSpacingRatio: Float,
)

/**
 * 度量结果（不可变纯数据；比值与同口径长度量并列，单位均随入参字号走，不出像素落位）。
 *
 * @param fontSizeSp 原样回传的预览字号。
 * @param ascentRatio 原样回传的上伸比例。
 * @param descentRatio 原样回传的下延比例。
 * @param lineSpacingRatio 原样回传的行距倍数。
 * @param ascent 上伸量（字号 × 上伸比例）。
 * @param descent 下延量（字号 × 下延比例）。
 * @param glyphLineHeight 字形行高（上伸量 + 下延量）。
 * @param lineBoxHeight 行框高（字号 × 行距倍数）。
 * @param baselineOffsetFromTop 基线距行框顶的位置（上半 leading + 上伸量）。
 * @param lineGap 行间距 / leading（行框高 − 字形行高）。
 * @param topLeading 上半 leading（行间距的一半，基线之上留白）。
 * @param bottomLeading 下半 leading（行间距的一半，基线之下留白）。
 */
data class PreviewMetric(
    val fontSizeSp: Float,
    val ascentRatio: Float,
    val descentRatio: Float,
    val lineSpacingRatio: Float,
    val ascent: Float,
    val descent: Float,
    val glyphLineHeight: Float,
    val lineBoxHeight: Float,
    val baselineOffsetFromTop: Float,
    val lineGap: Float,
    val topLeading: Float,
    val bottomLeading: Float,
)

/**
 * 状态机拒绝原因码：六类非法分支各一枚显式码；不存在裸字符串原因、不存在 `null` 兜底。
 */
enum class MetricRejectReason {

    /** 字号非正：字号 ≤ 0，字身占格无定义，交调用方修正字号入参。 */
    NON_POSITIVE_FONT_SIZE,

    /** 上伸 / 下延比例为负：负比例会把字形顶 / 底翻到基线另一侧，交调用方修正比例入参。 */
    NEGATIVE_EXTENT_RATIO,

    /** 行距倍数小于 1：行框压到字身以内，上下行串行；交调用方修正行距倍数。 */
    LINE_SPACING_BELOW_ONE,

    /** 字号超上限：超出预览字号档上限，发散失控；交调用方收敛字号档。 */
    FONT_SIZE_ABOVE_UPPER_BOUND,

    /** 字形行高小于字号：上伸下延合起来托不住一个字身，字形会被截；交调用方核对比例。 */
    LINE_HEIGHT_BELOW_FONT_SIZE,

    /** 基线落到行框外：基线位置（含下延）超出行框顶 / 底，预览字形越界；交调用方核对比例与行距。 */
    BASELINE_OUTSIDE_LINE_BOX,
}

/**
 * 状态机状态。三态覆盖：未度量 / 已度量 / 拒绝。
 * 所有可失败分支都携带原因或明细，不出现静默空白态。
 */
sealed interface PreviewMetricState {

    /**
     * 未度量：尚无一次有效度量请求；首次度量由 [PreviewMetricEvent.MeasureRequested] 迁入。
     */
    object Idle : PreviewMetricState

    /**
     * 已度量：六类校验全部通过，度量结果见 [metrics]。
     *
     * @param metrics 行高 / 基线 / 行间距度量结果。
     */
    data class Measured(
        val metrics: PreviewMetric,
    ) : PreviewMetricState

    /**
     * 拒绝：入参非法，[reason] 为结构化原因码，[detail] 带回触发分支的关键数值；
     * 原始入参在 [snapshot] 中原样保留，便于上层定位测量问题。
     *
     * @param reason 拒绝原因码，见 [MetricRejectReason]。
     * @param detail 可读说明，带回触发分支的关键数值。
     * @param snapshot 触发拒绝时的原始输入快照。
     */
    data class Rejected(
        val reason: MetricRejectReason,
        val detail: String,
        val snapshot: PreviewMetricInput,
    ) : PreviewMetricState
}

/**
 * 状态机事件。度量所需字号与比例在 [MeasureRequested] 内带入；
 * 本层不直接读注册表 / 测量框架，不接平台 `Paint` 度量。
 */
sealed interface PreviewMetricEvent {

    /**
     * 请求按给定字号、上伸下延比例与行距倍数度量预览行框。
     *
     * @param fontSizeSp 预览字号（sp）；≤ 0 落 [MetricRejectReason.NON_POSITIVE_FONT_SIZE]。
     * @param ascentRatio 上伸比例；< 0 落 [MetricRejectReason.NEGATIVE_EXTENT_RATIO]。
     * @param descentRatio 下延比例；< 0 落 [MetricRejectReason.NEGATIVE_EXTENT_RATIO]。
     * @param lineSpacingRatio 行距倍数；< 1 落 [MetricRejectReason.LINE_SPACING_BELOW_ONE]。
     */
    data class MeasureRequested(
        val fontSizeSp: Float,
        val ascentRatio: Float,
        val descentRatio: Float,
        val lineSpacingRatio: Float,
    ) : PreviewMetricEvent
}
