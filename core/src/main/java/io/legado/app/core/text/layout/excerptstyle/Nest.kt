package io.legado.app.core.text.layout.excerptstyle

/** 默认可注入嵌套层数上限：超过此层后缩进与字号层次已无版式收益，压到上限保留内容。 */
const val EXCERPT_DEFAULT_MAX_LEVELS = 4

/** 字号逐层递减档：内层不合规时按外层倍率再降一档（乘此系数）。 */
private const val SCALE_STEP_DOWN = 0.9

/**
 * 双层引文嵌套结果。
 *
 * @property spec 归一后的内层规格：层数递进一层、缩进累加一层、不合规字号降档兜底。
 * @property tooManyLevels 嵌套层数超上限、被压到上限的留痕；内容保留，不裁正文。
 * @property assumed 字号不合规、按外层减一档兜底的留痕。
 * @property invalid 嵌套结果存在被兜底归一的维度。
 */
data class NestResult(
    val spec: QuoteSpec,
    val tooManyLevels: Boolean,
    val assumed: Boolean,
    val invalid: Boolean,
)

/**
 * 引文嵌套件：把内层引文挂到外层之下。嵌套引文必须逐层更小、逐层内收；
 * 违反递减口径的内层字号被降档兜底，层数超上限被压到上限，正文内容一律保留。
 */
class Nest {

    /**
     * 合并内外两层规格。
     *
     * @param outer 外层引文规格。
     * @param inner 内层引文规格。
     * @param maxLevels 可注入层数上限；≤0 视为未注入，回落默认 [EXCERPT_DEFAULT_MAX_LEVELS]。
     */
    fun nest(outer: QuoteSpec, inner: QuoteSpec, maxLevels: Int = EXCERPT_DEFAULT_MAX_LEVELS): NestResult {
        val safeMaxLevels = if (maxLevels > 0) maxLevels else EXCERPT_DEFAULT_MAX_LEVELS
        val limitAssumed = maxLevels <= 0

        var level = outer.nestedLevel + 1
        var tooManyLevels = false
        if (level > safeMaxLevels) {
            tooManyLevels = true
            level = safeMaxLevels
        }

        // 内层缩进在外层基础上再递进一层：两层缩进累加，层次差由缩进量拉开。
        val indent = outer.indentPx + inner.indentPx

        val scaleViolation = inner.sizeScale >= outer.sizeScale
        var scale = inner.sizeScale
        var scaleAssumed = false
        if (scaleViolation) {
            scaleAssumed = true
            val stepped = outer.sizeScale * SCALE_STEP_DOWN
            scale = if (stepped > 0.0 && stepped <= 1.0) stepped else EXCERPT_FALLBACK_SIZE_SCALE
        }

        val assumed = scaleAssumed || limitAssumed
        val invalid = scaleViolation || limitAssumed

        val spec = QuoteSpec(
            indentPx = indent.coerceAtLeast(0),
            sizeScale = scale,
            nestedLevel = level,
            keepQuoteMarks = inner.keepQuoteMarks,
            invalid = invalid,
            clamped = false,
            assumed = assumed,
            marksDropped = inner.marksDropped,
        )

        return NestResult(
            spec = spec,
            tooManyLevels = tooManyLevels,
            assumed = assumed,
            invalid = invalid,
        )
    }
}
