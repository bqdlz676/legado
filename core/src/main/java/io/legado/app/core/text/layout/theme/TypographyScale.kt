package io.legado.app.core.text.layout.theme

import kotlin.math.pow

/**
 * 六级字号阶：注 / 引 / 正文 / 小标 / 中标 / 大标，由基础字号与模数逐级派生。
 *
 * 〔为什么一处推导〕字号阶、行高若各页面自定一套，翻书时同级文字会跳档；阶表只从
 * 基础字号 + 模数推出，全站同口径。模数取 1.125 / 1.2 / 1.25 等比例，相邻级倍率恒定。
 */
enum class TypeScaleLevel(val label: String, val stepOffset: Int) {
    NOTE("注", -2),
    QUOTE("引", -1),
    BODY("正文", 0),
    SUBHEAD("小标", 1),
    MIDHEAD("中标", 2),
    HEAD("大标", 3);

    companion object {
        /** 声明序即阶序：端点 NOTE（最小）与 HEAD（最大），越界索引钳到这两端。 */
        val ORDERED: List<TypeScaleLevel> = entries.toList()
    }
}

/** 一阶度量：字号、行高与是否来自越界钳制。 */
data class ScaleStep(
    val level: TypeScaleLevel,
    val fontSize: Float,
    val lineHeight: Float,
    val clamped: Boolean,
)

/**
 * 字号阶表：[baseSize] 为正文基准字号，[modulus] 为相邻级倍率；行高默认 [DEFAULT_LINE_RATIO]
 * 倍字号，可按级覆盖。
 */
class TypographyScale(
    val baseSize: Float,
    val modulus: Float,
    val lineRatio: Float = DEFAULT_LINE_RATIO,
    private val ratioOverrides: Map<TypeScaleLevel, Float> = emptyMap(),
) {

    /** 该级行高倍率：覆盖表优先，否则取默认倍率。 */
    fun ratioFor(level: TypeScaleLevel): Float =
        ratioOverrides[level] ?: lineRatio

    /** 该级字号：基础字号 × 模数^级偏移；负偏移即逐级缩小。 */
    fun fontSize(level: TypeScaleLevel): Float =
        (baseSize * modulus.toDouble().pow(level.stepOffset.toDouble())).toFloat()

    /** 该级行高：字号 × 该级倍率；倍率不变则行高随字号线性同比缩放。 */
    fun lineHeight(level: TypeScaleLevel): Float =
        fontSize(level) * ratioFor(level)

    /**
     * 按序号取一阶：序号越界钳到端点（0 → 注，末位 → 大标）并标 [ScaleStep.clamped]；
     * 钳制只挪序号，不改阶表本身。
     */
    fun step(index: Int): ScaleStep {
        val size = TypeScaleLevel.ORDERED.size
        val clamped = index < 0 || index >= size
        val safe = index.coerceIn(0, size - 1)
        val level = TypeScaleLevel.ORDERED[safe]
        return ScaleStep(
            level = level,
            fontSize = fontSize(level),
            lineHeight = lineHeight(level),
            clamped = clamped,
        )
    }

    /** 六级全量：按阶序返回，均未钳制。 */
    fun all(): List<ScaleStep> = TypeScaleLevel.ORDERED.map { level ->
        ScaleStep(level, fontSize(level), lineHeight(level), clamped = false)
    }

    companion object {
        /** 默认行高倍率：字号的 1.6 倍；阅读排版的宽松行距基线，可按级覆盖。 */
        const val DEFAULT_LINE_RATIO: Float = 1.6f
    }
}
