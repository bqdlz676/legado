package io.legado.app.core.globe.sun2

import kotlin.math.round
import kotlin.math.tan
import kotlin.math.toRadians

/**
 * 日出/日落可行性判定结果。
 *
 * @param cosH 日出日落时角余弦：cosH = −tan φ · tan δ
 * @param rising 当日太阳至少能升起（|cosH| ≤ 1，含恰为 ±1 的极界）
 * @param setting 当日太阳至少会落下（与 rising 同口径；极昼/极夜两侧判 false）
 * @param noRise 极夜：cosH > 1，全天太阳不升
 * @param noSet 极昼：cosH < −1，全天太阳不落
 */
data class RiseSet(
    val cosH: Double,
    val rising: Boolean,
    val setting: Boolean,
    val noRise: Boolean,
    val noSet: Boolean,
)

/**
 * 太阳时角与日出日落时角。
 *
 * 口径与兜底理由：
 * - 时角 H = 15°·(地方时 − 12)，0 时角对应正南中天；本件把 H 折到 [-180,180]。
 * - 日出日落条件 |cosH| ≤ 1；cosH 恰为 +1 或 −1 是极昼/极夜边界，仍按可升可落记，不抛。
 * - 输入 NaN/±Inf 返 cosH=0、可行性 false 的安全快照，不除零不抛异常。
 * - 本件只依赖 kotlin.math，不引用 sun2 其他类型。
 */
object Hour {

    /** 每小时时角增量（度/小时）。 */
    const val DEG_PER_HOUR: Double = 15.0

    /**
     * 由地方时换算时角（度）。
     *
     * @param localHours 地方时（小时，24 制）；任意值皆可传入
     */
    fun localHourAngle(localHours: Double): Double {
        if (localHours.isNaN() || localHours.isInfinite()) return 0.0
        val raw = DEG_PER_HOUR * (localHours - 12.0)
        return raw - 360.0 * round(raw / 360.0)
    }

    /**
     * 日出日落时角余弦与可行性。
     *
     * @param lat 观测地纬度（度）
     * @param decl 当日太阳赤纬（度）
     */
    fun riseSet(lat: Double, decl: Double): RiseSet {
        if (lat.isNaN() || decl.isNaN() || lat.isInfinite() || decl.isInfinite()) {
            return RiseSet(0.0, rising = false, setting = false, noRise = false, noSet = false)
        }
        val cosH = -tan(lat.toRadians()) * tan(decl.toRadians())
        val noRise = cosH > 1.0
        val noSet = cosH < -1.0
        val feasible = !noRise && !noSet
        return RiseSet(cosH, rising = feasible, setting = feasible, noRise = noRise, noSet = noSet)
    }
}
