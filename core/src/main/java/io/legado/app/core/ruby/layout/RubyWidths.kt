package io.legado.app.core.ruby.layout

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 注音夹批 · 宽度折算规则（纯函数，确定性，无字体引擎依赖）。
 *
 * 口径：槽宽取字身宽与注音宽的最大值（上下叠排两向不重叠）；注音允许略宽于字身，
 * 超出 [MAX_RUBY_RATIO] 比例才判超宽；超宽先压缩，压缩系数压不进可读下限再按音节换行。
 */
object RubyWidths {

    /** 注音宽 / 字身宽允许的最大比例：超过才判超宽；略宽于字是注音常态，不压。 */
    const val MAX_RUBY_RATIO: Float = 1.5f

    /** 压缩系数可读下限：压到此系数以下注音不可读，宁可换行也不再压。 */
    const val MIN_COMPRESS_FACTOR: Float = 0.6f

    /** 浮点比较容差：宽 / 比例判定在此区间内视为并列，避免边界抖动。 */
    const val EPSILON: Float = 1e-6f

    /**
     * 槽宽 = max(字身宽, 注音宽)。
     * 为什么取大者：注音叠在字上方，横向两向都要占宽；取小者会让邻槽注音侵入。
     */
    fun slotWidth(glyph: RubyGlyph): Float = max(glyph.glyphWidth, glyph.rubyWidth)

    /**
     * 判定注音是否超宽：注音宽 > 字身宽 × [MAX_RUBY_RATIO]。
     * 字身宽非正由门面闸收口，本件只做比例比较。
     */
    fun overflows(glyph: RubyGlyph): Boolean =
        glyph.rubyWidth > glyph.glyphWidth * MAX_RUBY_RATIO + EPSILON

    /**
     * 压缩系数 = 目标宽 / 原形注音宽，钳在 [MIN_COMPRESS_FACTOR, 1]。
     * @param glyph 槽几何。
     * @param targetWidth 压缩目标宽（通常为字身宽 × 允许比例）。
     * @return 系数；原形已不超目标宽返 1（不压）；低于下限钳到下限，由排布件改走换行。
     */
    fun compressFactor(glyph: RubyGlyph, targetWidth: Float): Float {
        if (glyph.rubyWidth <= targetWidth + EPSILON) return 1f
        if (targetWidth <= EPSILON) return MIN_COMPRESS_FACTOR
        val raw = targetWidth / glyph.rubyWidth
        return min(1f, max(MIN_COMPRESS_FACTOR, raw))
    }

    /**
     * 注音按音节折成上下两段：音节数 ≤ 1 时整串留上段、下段为空；
     * 多音节按半数切点（前半向上、后半向下），不在音节中间断音。
     * @return 上段注音、下段注音（下段可空串）。
     */
    fun splitRuby(glyph: RubyGlyph): Pair<String, String> {
        val syllables = glyph.rubyText.trim().split(' ').filter { it.isNotEmpty() }
        if (syllables.size <= 1) return glyph.rubyText.trim() to ""
        val mid = ceil(syllables.size / 2.0).toInt()
        return syllables.take(mid).joinToString(" ") to syllables.drop(mid).joinToString(" ")
    }
}
