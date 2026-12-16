package io.legado.app.core.text.layout.readtime

/**
 * 剩余时长估算回执（分钟）。
 *
 * @property minutes 落地分钟数；不足 1 分钟返 1，长书照实返，不截顶。
 * @property done 剩余字数 ≤0：已读完，返 0。
 * @property fallback 实测速度不可信（≤0 或非有限），借用默认速度估算。
 * @property underMinute 真实估时不足 1 分钟；落地返 1，显示「不足 1 分钟」而数字不为 0。
 * @property longHaul 估时 >600 分钟；照实返回，长书确实要读很久，不许截顶骗人。
 */
data class RemainResult(
    val minutes: Double,
    val done: Boolean,
    val fallback: Boolean,
    val underMinute: Boolean,
    val longHaul: Boolean,
)

/**
 * 剩余阅读时长：按剩余字数与速度折算分钟，坏输入逐层兜底。
 *
 * 为什么 done 优先于速度坏：字数已读完时，速度口径不再有意义，先标 done 返 0，
 * 不把「读完」误判成「速度缺失」。
 */
object Remain {

    /** 长书阈值：超过此分钟数标 longHaul，照实返回不截顶。 */
    const val LONG_HAUL_MINUTES: Double = 600.0

    /**
     * @param remainingChars 剩余正文字数；≤0 标 done。
     * @param speed 实测字/分；≤0 或非有限走 [fallbackSpeed]。
     * @param fallbackSpeed 借用的默认字/分；自身也非法时回落到 [Default.FALLBACK_RATE]。
     */
    fun remain(
        remainingChars: Long,
        speed: Double,
        fallbackSpeed: Double = Default.FALLBACK_RATE,
    ): RemainResult {
        if (remainingChars <= 0L) {
            return RemainResult(
                minutes = 0.0,
                done = true,
                fallback = false,
                underMinute = false,
                longHaul = false,
            )
        }

        var effective = speed
        var fallback = false
        if (effective <= 0.0 || !effective.isFinite()) {
            effective = if (fallbackSpeed > 0.0 && fallbackSpeed.isFinite()) {
                fallbackSpeed
            } else {
                Default.FALLBACK_RATE
            }
            fallback = true
        }

        val raw = remainingChars.toDouble() / effective
        if (raw < 1.0) {
            return RemainResult(
                minutes = 1.0,
                done = false,
                fallback = fallback,
                underMinute = true,
                longHaul = false,
            )
        }

        return RemainResult(
            minutes = raw,
            done = false,
            fallback = fallback,
            underMinute = false,
            longHaul = raw > LONG_HAUL_MINUTES,
        )
    }
}
