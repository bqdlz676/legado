package io.legado.app.core.paginate.measure

/**
 * 正文块尺寸测量契约（sealed）：正常态给出块内行数、各行宽与像素高；三类边界态带非空
 * [reason]，空文本、度量参数非法、宽度不足以容纳任何一个可排单位均显式分流，不造零尺寸块。
 *
 * 为什么归 core：给定文本与度量参数后的折行占高是确定性几何计算；不读系统钟、不触 IO、
 * 不持视图状态，时间戳由 [atMs] 入参传入，本层不解释时钟来源。
 */
sealed class MeasureResult {

    /**
     * 测量成功：[lineCount] 为折行后的行数，[pixelHeight] 为 [lineCount] × 行高，
     * [lineWidths] 为每行累计推进宽（px，顺序与行序一致），[fitsHeight] 表示占高是否
     * 未超可用高度；[atMs] 为上层传入的测量时刻。
     */
    data class Measured(
        val block: String,
        val lineCount: Int,
        val pixelHeight: Double,
        val lineWidths: List<Double>,
        val fitsHeight: Boolean,
        val atMs: Long,
    ) : MeasureResult()

    /** 文本为空或全空白：没有可排字符，[reason] 说明入口为空；空白块不由本层造占位。 */
    data class TextEmpty(val reason: String) : MeasureResult()

    /** 度量参数非法：字号 / 行高 / 可用宽高必须为正、字距不得为负，[reason] 带传入取值。 */
    data class MetricsInvalid(val reason: String) : MeasureResult()

    /** 可用宽过小：连最窄可排单位（半角字符推进宽）都放不下，[reason] 带宽度与字号口径。 */
    data class WidthTooNarrow(val reason: String) : MeasureResult()
}
