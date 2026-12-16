package io.legado.app.core.text.layout.colcap

/**
 * 标点占位策略。
 *
 * 〔口径〕
 * - [STRICT]：标点也占整格（1 当量），不做悬挂让行。
 * - [LOOSE]：行末标点悬挂，不计当量（0）。
 * - [HALF]：标点折半格（0.5 当量）。
 * - [UNKNOWN]：调用方传入未识别策略的兜底哨兵，回落 [HALF] 并标 assumed。
 */
enum class PunctPolicy { STRICT, LOOSE, HALF, UNKNOWN }

/**
 * 文本整列适配结果。
 *
 * 〔口径〕
 * - [fits]：全文当量不越列高；[cut]：越列高，[placeable] 为最大可放字符数（码点边界，
 *   不切进代理对）；[empty]：文本为空。
 * - [consumed]：已放当量；[totalCodePoints]：文本码点总数，被切字符数 = 总数 − 可放数。
 */
data class FitResult(
    val fits: Boolean,
    val cut: Boolean,
    val empty: Boolean,
    val invalid: Boolean,
    val assumed: Boolean,
    val consumed: Double,
    val placeable: Int,
    val totalCodePoints: Int,
)

/**
 * 文本能否整列放下的折算：逐码点累计当量，越列高即按码点边界切。
 *
 * 为什么按码点而不是 UTF-16 单元遍历：代理对（表情、扩展汉字）若按单元计数，切点可能
 * 劈掉一个码点，落出半个代理对的乱码；遍历 codePoint 保证切点只落在完整字符边界上。
 */
class Fit {

    /**
     * 直接判定文本能否整列放下。
     *
     * @param text 待排文本；空串标 [FitResult.empty]。
     * @param colHeightPx 列高像素；≤0 或非有限判 invalid。
     * @param fullCharPx 全角字像素尺寸；≤0 或非有限判 invalid。
     * @param policy 标点策略；未识别回落 [PunctPolicy.HALF] 标 assumed。
     */
    fun fit(text: String, colHeightPx: Double, fullCharPx: Double, policy: PunctPolicy): FitResult {
        if (text.isEmpty()) {
            return FitResult(
                fits = false, cut = false, empty = true, invalid = false, assumed = false,
                consumed = 0.0, placeable = 0, totalCodePoints = 0,
            )
        }

        var effectivePolicy = policy
        var assumed = false
        var invalid = false
        if (policy == PunctPolicy.UNKNOWN) {
            effectivePolicy = PunctPolicy.HALF
            assumed = true
            invalid = true
        }

        val geometryBad = !colHeightPx.isFinite() || colHeightPx <= 0.0 ||
            !fullCharPx.isFinite() || fullCharPx <= 0.0
        val totalCodePoints = text.codePointCount(0, text.length)
        if (geometryBad) {
            return FitResult(
                fits = false, cut = false, empty = false, invalid = true, assumed = assumed,
                consumed = 0.0, placeable = 0, totalCodePoints = totalCodePoints,
            )
        }

        val maxEquiv = colHeightPx / fullCharPx
        val epsilon = 1e-9
        var used = 0.0
        var placeable = 0
        var cut = false

        val iterator = text.codePoints().iterator()
        while (iterator.hasNext()) {
            val codePoint = iterator.nextInt()
            val cost = costOf(codePoint, effectivePolicy)
            if (used + cost > maxEquiv + epsilon) {
                cut = true
                break
            }
            used += cost
            placeable += 1
        }

        return FitResult(
            fits = !cut, cut = cut, empty = false, invalid = invalid, assumed = assumed,
            consumed = used, placeable = placeable, totalCodePoints = totalCodePoints,
        )
    }

    /** 单码点当量：标点按策略折算，其余字符按全角 1 当量。 */
    private fun costOf(codePoint: Int, policy: PunctPolicy): Double =
        if (isPunctuation(codePoint)) punctCost(policy) else 1.0

    private fun punctCost(policy: PunctPolicy): Double = when (policy) {
        PunctPolicy.STRICT -> 1.0
        PunctPolicy.LOOSE -> 0.0
        PunctPolicy.HALF -> 0.5
        PunctPolicy.UNKNOWN -> 0.5
    }

    /** 标点判定：ASCII 标点、通用标点、CJK 符号标点、全角形式标点四个块。 */
    private fun isPunctuation(cp: Int): Boolean {
        if (cp in 0x21..0x2F || cp in 0x3A..0x40 || cp in 0x5B..0x60 || cp in 0x7B..0x7E) return true
        if (cp in 0x2000..0x206F) return true
        if (cp in 0x3000..0x303F) return true
        if (cp in 0xFF01..0xFF0F || cp in 0xFF1A..0xFF20 || cp in 0xFF3B..0xFF40) return true
        if (cp in 0xFF5B..0xFF5E || cp in 0xFF61..0xFF64) return true
        return false
    }
}
