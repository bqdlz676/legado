package io.legado.app.core.globe.sun2

import kotlin.math.round
import kotlin.math.sin
import kotlin.math.toRadians

/**
 * 太阳赤纬近似（度）：Cooper 公式 δ ≈ 23.45°·sin[360°/365·(N−81)]。
 *
 * 口径与兜底理由：
 * - 年积日 N 超界按 365 日整周折算：366→1、0→365、-1→364；闰年偏置不在本件纠。
 * - NaN/±Inf 返 0.0（春分/秋分赤道口径），不抛异常，防脏日序污染时角链路。
 * - 近似精度约 0.5°，只做场景级太阳位置；精密天文历表归后续天象层。
 * - 本件只依赖 kotlin.math，不引用 sun2 其他类型。
 */
object Decl {

    /** 地轴倾角近似（度）。 */
    const val OBLIQUITY: Double = 23.45

    /** 回归日数。 */
    const val YEAR_DAYS: Double = 365.0

    /** 公式相位偏移（日），使春分点对齐 3/21 前后。 */
    const val PHASE_OFFSET: Double = 81.0

    /**
     * 计算当日太阳赤纬。
     *
     * @param dayOfYear 年积日（1..365）；超界自动整周折算
     */
    fun declination(dayOfYear: Double): Double {
        if (dayOfYear.isNaN() || dayOfYear.isInfinite()) return 0.0
        var n = dayOfYear - YEAR_DAYS * round(dayOfYear / YEAR_DAYS)
        if (n < 1.0) n += YEAR_DAYS
        if (n > YEAR_DAYS) n -= YEAR_DAYS
        val phase = 360.0 / YEAR_DAYS * (n - PHASE_OFFSET)
        return OBLIQUITY * sin(phase.toRadians())
    }
}
