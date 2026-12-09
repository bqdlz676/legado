package io.legado.app.core.paginate.measure

import kotlin.math.maxOf

/**
 * 字体度量参数（不可变纯数据；测量函数只读它，不就地改动）。
 *
 * @param fontSize 字号基准（px）：整字推进宽取一个字号，半角取半个字号；必须为正
 * @param lineHeight 行高（px）：每行占高，像素高 = 行数 × 行高；必须为正
 * @param availWidth 可用宽（px）：折行宽度上限；必须为正
 * @param availHeight 可用高（px）：仅用于判断占高是否超界；必须为正
 * @param letterSpacing 字距（px）：叠到每个非零宽可排单位推进宽上；不得为负
 */
data class FontMetrics(
    val fontSize: Double,
    val lineHeight: Double,
    val availWidth: Double,
    val availHeight: Double,
    val letterSpacing: Double,
)

/**
 * 纯函数正文块测量器（纯 JVM）：按度量参数把文本折行，输出行数、各行宽与像素高。
 *
 * 为什么归 core：折行占高是给定文本与参数后的确定性几何计算，同输入两次调用逐字一致；
 * 不依赖平台字体库、不读系统钟、不触 IO，时间戳由 [atMs] 入参传入。字符宽度口径在本件
 * 内以字符类别的固定模型估算（整字 / 半角 / 零宽 / 制表符 / 代理对），真实字形排宽归接线层。
 */
object TextMeasure {

    /** 制表符步宽（字号倍数）：按固定 2 个整字宽推进，不做随词尾对齐的弹性制表。 */
    private const val TAB_ADVANCE_EM: Double = 2.0

    /** 半角字符推进宽占字号比例；半角拉丁 / 数字 / 标点按此比例。 */
    private const val HALF_WIDTH_RATIO: Double = 0.5

    /**
     * 测量入口：[block] 按 [metrics] 折行，返回行数、各行宽、像素高与是否超可用高。
     * 适用条件：[block] 非空非空白、[metrics] 全部为正且字距非负、可用宽放得下一个半角字。
     */
    fun measure(block: String, metrics: FontMetrics, atMs: Long): MeasureResult {
        validate(metrics)?.let { return it }
        if (block.isBlank()) {
            return MeasureResult.TextEmpty("待测量文本为空或全空白，没有可排字符")
        }
        val halfAdvance = metrics.fontSize * HALF_WIDTH_RATIO
        if (metrics.availWidth < halfAdvance + maxOf(0.0, metrics.letterSpacing)) {
            return MeasureResult.WidthTooNarrow(
                "可用宽 ${metrics.availWidth} 放不下一个半角字（半角推进宽 $halfAdvance，字距 ${metrics.letterSpacing}）",
            )
        }

        val units = unitsOf(block, metrics.fontSize, metrics.letterSpacing)
        val lineWidths = mutableListOf<Double>()
        var current = 0.0
        for (advance in units) {
            if (advance == 0.0) {
                // 零宽字符不占推进宽，挂在当前行末尾，不触发折行。
                continue
            }
            if (current > 0.0 && current + advance > metrics.availWidth) {
                lineWidths += current
                current = advance
            } else {
                current += advance
            }
        }
        if (current > 0.0 || lineWidths.isEmpty()) {
            lineWidths += current
        }
        val lineCount = lineWidths.size
        val pixelHeight = lineCount * metrics.lineHeight
        return MeasureResult.Measured(
            block = block,
            lineCount = lineCount,
            pixelHeight = pixelHeight,
            lineWidths = lineWidths,
            fitsHeight = pixelHeight <= metrics.availHeight,
            atMs = atMs,
        )
    }

    /**
     * 度量参数校验闸：字号 / 行高 / 可用宽高必须为正，字距不得为负；任一不过即终结，
     * 返回带取值的非法态；全过返回 `null`。
     */
    private fun validate(metrics: FontMetrics): MeasureResult.MetricsInvalid? {
        if (metrics.fontSize <= 0.0) {
            return MeasureResult.MetricsInvalid("字号必须为正，当前 ${metrics.fontSize}")
        }
        if (metrics.lineHeight <= 0.0) {
            return MeasureResult.MetricsInvalid("行高必须为正，当前 ${metrics.lineHeight}")
        }
        if (metrics.availWidth <= 0.0) {
            return MeasureResult.MetricsInvalid("可用宽必须为正，当前 ${metrics.availWidth}")
        }
        if (metrics.availHeight <= 0.0) {
            return MeasureResult.MetricsInvalid("可用高必须为正，当前 ${metrics.availHeight}")
        }
        if (metrics.letterSpacing < 0.0) {
            return MeasureResult.MetricsInvalid("字距不得为负，当前 ${metrics.letterSpacing}")
        }
        return null
    }

    /**
     * 把文本展开为逐单位推进宽序列：代理对整体按整字计量；零宽字符推进为 0；制表符按
     * 固定步宽；CJK / 假名 / 全角标点 / 全角符号按整字；其余可打印字符按半角。
     */
    private fun unitsOf(block: String, fontSize: Double, letterSpacing: Double): List<Double> {
        val out = mutableListOf<Double>()
        var i = 0
        while (i < block.length) {
            val high = block[i]
            if (Character.isHighSurrogate(high) && i + 1 < block.length &&
                Character.isLowSurrogate(block[i + 1])
            ) {
                // 代理对（含 BMP 外 emoji / 扩展汉字）：整字一单位，不拆成两半计量。
                out += fontSize + letterSpacing
                i += 2
                continue
            }
            val code = high.code
            when {
                isZeroWidth(code) -> out += 0.0
                high == '\t' -> out += TAB_ADVANCE_EM * fontSize
                isFullWidth(code) -> out += fontSize + letterSpacing
                else -> out += fontSize * HALF_WIDTH_RATIO + letterSpacing
            }
            i += 1
        }
        return out
    }

    /** 零宽字符集：零宽空格 / 连接符 / 词连接符 / 字节序标记，推进宽恒为 0。 */
    private fun isZeroWidth(code: Int): Boolean = when (code) {
        0x200B, 0x200C, 0x200D, 0x2060, 0xFEFF, 0x2061, 0x200E, 0x200F -> true
        else -> false
    }

    /** 整字宽类别：CJK 统一表意 / 扩展 A / 兼容表意、假名、CJK 标点、全角拉丁与符号。 */
    private fun isFullWidth(code: Int): Boolean = when (code) {
        in 0x3400..0x4DBF,
        in 0x4E00..0x9FFF,
        in 0xF900..0xFAFF,
        in 0x3040..0x30FF,
        in 0x3000..0x303F,
        in 0xFF00..0xFFEF -> true
        else -> false
    }
}
