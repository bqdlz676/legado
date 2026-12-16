package io.legado.app.core.text.layout.inkbleed

import kotlin.math.abs

/**
 * 非线性增益：浓墨压暗（覆盖率向 1 收），淡墨提亮边缘（浅处向纸白褪，模拟洇出的灰边）。
 * 规格参数越界钳制标 [Result.clamped]；输出钳 0..1；全 0 场标 [Result.empty] 原样返回。
 *
 * 曲线口径（阈值与强度同取 spec 权重，避免上游再传一套常数）：
 *  - 浓墨（ink ≥ dryWeight）：`out = ink + dryWeight × (1 − ink)`，向 1 压暗；
 *  - 淡墨（ink < dryWeight）：`out = ink × (1 − wetWeight)`，浅处继续褪向纸白。
 */
object InkGain {

    /** 空场判据：逐点绝对值均不超此值即视为全 0。 */
    const val EMPTY_EPS: Double = 1e-9

    /**
     * @param field 覆盖率场，行优先。
     * @param spec 洇墨规格；非法规格原样回传，不做增益。
     */
    fun gain(field: List<Double>, spec: BleedSpec): Result {
        if (spec.invalid) return Result(field, clamped = spec.clamped, empty = false)

        val empty = field.isNotEmpty() && field.all { it.isFinite() && abs(it) <= EMPTY_EPS }
        if (empty) return Result(field, clamped = spec.clamped, empty = true)

        var fieldClamped = false
        val out = field.map { raw ->
            val nan = !raw.isFinite()
            val bad = nan || raw < 0.0 || raw > 1.0
            fieldClamped = fieldClamped || bad
            val ink = if (nan) 0.0 else raw.coerceIn(0.0, 1.0)
            val boosted = if (ink >= spec.dryWeight) {
                ink + spec.dryWeight * (1.0 - ink)
            } else {
                ink * (1.0 - spec.wetWeight)
            }
            boosted.coerceIn(0.0, 1.0)
        }
        return Result(out, clamped = spec.clamped || fieldClamped, empty = false)
    }

    /**
     * @param field 增益后场；空场 / 非法规格原样回传输入。
     * @param clamped 规格参数或场值越界被钳制时为真。
     * @param empty 输入全 0 场时为真（原样返回，不做逐点增益）。
     */
    data class Result(
        val field: List<Double>,
        val clamped: Boolean,
        val empty: Boolean,
    )
}
