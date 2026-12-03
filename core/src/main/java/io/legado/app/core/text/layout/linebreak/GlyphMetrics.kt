package io.legado.app.core.text.layout.linebreak

/**
 * 字宽分档：全宽 / 半宽 / 可压缩。
 *
 * 〔三档口径〕
 * - [FULL]：全宽字符（汉字、全角符号等），advance 取 [GlyphMetrics.fullWidth]；
 * - [HALF]：半宽字符（ASCII 字母、数字、半角符号），advance 取 [GlyphMetrics.halfWidth]；
 * - [COMPRESSIBLE]：可压缩标点（避头尾禁则表内的标点），正常按全宽占位，
 *   挤压口径下收窄到 [GlyphMetrics.compressWidth]，供 Squeeze 策略在版心内腾位。
 */
enum class GlyphWidthTier { FULL, HALF, COMPRESSIBLE }

/**
 * 字宽策略值对象：字宽由调用方注入，内核不查字体表、不读资产、不量真实字形。
 *
 * 为什么只分档不逐字量宽：断行内核只需要「是否超宽」的相对尺度；真实字形宽度
 * 由排版层按字体回贴。档位宽缺省 1.0 / 0.5 / 0.25，上层可按字号、字面覆写；
 * [overrides] 给个别字符（西文连字、特殊符号）留单点覆写口，缺省为空表。
 *
 * 不可变纯值对象：不持状态、不读时钟、不引平台 API。
 */
data class GlyphMetrics(
    val fullWidth: Double,
    val halfWidth: Double,
    val compressWidth: Double,
    val overrides: Map<Char, Double> = emptyMap(),
) {

    /** 字符分档：禁则标点先判可压缩，其余按码位区间判全宽 / 半宽。 */
    fun tierOf(c: Char): GlyphWidthTier = when {
        BreakRules.isLineStartForbidden(c) || BreakRules.isLineEndForbidden(c) ->
            GlyphWidthTier.COMPRESSIBLE
        isFullWidthCode(c) -> GlyphWidthTier.FULL
        else -> GlyphWidthTier.HALF
    }

    /** 正常占位宽（挤压前）；覆写表优先，其次按档取宽。 */
    fun widthOf(c: Char): Double = overrides[c] ?: when (tierOf(c)) {
        GlyphWidthTier.FULL -> fullWidth
        GlyphWidthTier.HALF -> halfWidth
        GlyphWidthTier.COMPRESSIBLE -> fullWidth
    }

    /** 挤压后占位宽：可压缩标点取压缩档，其余字符与正常宽同值。 */
    fun compressedWidthOf(c: Char): Double = when (tierOf(c)) {
        GlyphWidthTier.COMPRESSIBLE -> compressWidth
        else -> widthOf(c)
    }

    /** 字符是否可压缩入窄档。 */
    fun isCompressible(c: Char): Boolean = tierOf(c) == GlyphWidthTier.COMPRESSIBLE

    /** 全宽码位：CJK 统一表意文字、CJK 符号标点、全角形式段。 */
    private fun isFullWidthCode(c: Char): Boolean {
        val code = c.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3000..0x303F ||
            code in 0xFF00..0xFFEF
    }

    companion object {

        /** 缺省全宽：一格。 */
        const val DEFAULT_FULL_WIDTH: Double = 1.0

        /** 缺省半宽：半格。 */
        const val DEFAULT_HALF_WIDTH: Double = 0.5

        /** 缺省压缩宽：四分之一格，供挤压口径腾位。 */
        const val DEFAULT_COMPRESS_WIDTH: Double = 0.25

        /** 出厂缺省策略；与无参口径同值，供接线层显式传「内核默认」。 */
        val Default: GlyphMetrics = GlyphMetrics(
            fullWidth = DEFAULT_FULL_WIDTH,
            halfWidth = DEFAULT_HALF_WIDTH,
            compressWidth = DEFAULT_COMPRESS_WIDTH,
        )
    }
}
