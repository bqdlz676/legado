package io.legado.app.core.a2.sky2

/**
 * 上中天回执。
 *
 * @param altitudeDeg 中天时刻的地平高度（度）；上中天取子午圈北侧最大高度
 * @param hoursToTransit 距上中天的小时数（时角西向为正；负值表示已过中天）
 * @param aboveHorizon 中天高度是否在地平阈值之上
 * @param invalid 输入非有限量，中天判定不可算
 */
data class TransitResult(
    val altitudeDeg: Double,
    val hoursToTransit: Double,
    val aboveHorizon: Boolean,
    val invalid: Boolean,
)

/**
 * 可见性回执。
 *
 * @param visible 高度达到可见阈值
 * @param altitudeDeg 判定所用高度角（度）
 * @param marginDeg 高出阈值的余量；在地平下为负
 * @param invalid 高度输入非有限量，可见性不可判
 */
data class VisibilityResult(
    val visible: Boolean,
    val altitudeDeg: Double,
    val marginDeg: Double,
    val invalid: Boolean,
)

/**
 * 上中天时刻与天体可见性判定。
 *
 * 为什么中天高度只取纬度与赤纬：上中天时角为 0，周日圈与子午圈相交，高度 = 90° − |φ − δ|；
 * 大气折射、蒙气差与地平消光不在本件修正，可见性只按几何高度判。
 */
object SkyObservation {

    /** 可见性默认阈值：地平高度 0°。 */
    const val HORIZON_THRESHOLD_DEG: Double = 0.0

    /** 每小时对应的时角度数：地球自转 360° / 24h。 */
    private const val DEG_PER_HOUR: Double = 15.0

    /**
     * 由赤纬 [decDeg]、观测纬度 [latitudeDeg]、当前时角 [hourAngleDeg] 推中天回执。
     * 时角西向为正；距中天小时数 = −时角 / 15°，负值表示已过中天。
     */
    fun transit(decDeg: Double, latitudeDeg: Double, hourAngleDeg: Double): TransitResult {
        if (decDeg.isNaN() || decDeg.isInfinite() ||
            latitudeDeg.isNaN() || latitudeDeg.isInfinite() ||
            hourAngleDeg.isNaN() || hourAngleDeg.isInfinite()
        ) {
            return TransitResult(Double.NaN, Double.NaN, aboveHorizon = false, invalid = true)
        }
        val dec = decDeg.coerceIn(-90.0, 90.0)
        val lat = latitudeDeg.coerceIn(-90.0, 90.0)
        val altitude = 90.0 - Math.abs(lat - dec)
        val hoursToTransit = -hourAngleDeg / DEG_PER_HOUR
        return TransitResult(
            altitudeDeg = altitude,
            hoursToTransit = hoursToTransit,
            aboveHorizon = altitude > HORIZON_THRESHOLD_DEG,
            invalid = false,
        )
    }

    /** 高度 [altitudeDeg] 是否达到可见阈值 [thresholdDeg]；余量为高出阈值的度数。 */
    fun visibility(altitudeDeg: Double, thresholdDeg: Double = HORIZON_THRESHOLD_DEG): VisibilityResult {
        if (altitudeDeg.isNaN() || altitudeDeg.isInfinite()) {
            return VisibilityResult(visible = false, altitudeDeg = Double.NaN, marginDeg = Double.NaN, invalid = true)
        }
        val margin = altitudeDeg - thresholdDeg
        return VisibilityResult(
            visible = margin >= 0.0,
            altitudeDeg = altitudeDeg,
            marginDeg = margin,
            invalid = false,
        )
    }
}
