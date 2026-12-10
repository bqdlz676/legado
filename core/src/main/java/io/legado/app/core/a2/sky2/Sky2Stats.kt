package io.legado.app.core.a2.sky2

/**
 * 天球观测画像只读快照。
 *
 * 为什么用不可变快照：计数在坐标换算与可见性链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param calls 换算 / 判定上报总次数
 * @param wrapped 圆周越界经归一的次数
 * @param invalid 输入非有限量次数
 * @param visible 判定为可见的天体次数
 * @param transitsAbove 上中天仍在地平之上的次数
 * @param averageAltitude 有效判定的平均高度角；无判定为 0，不除零
 */
data class Sky2Stats(
    val calls: Long,
    val wrapped: Long,
    val invalid: Long,
    val visible: Long,
    val transitsAbove: Long,
    val averageAltitude: Double,
) {

    companion object {
        /** 空基线：计数归零、平均高度 0，避免下游拆 null。 */
        val Empty: Sky2Stats = Sky2Stats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：坐标换算、中天、可见性结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，坐标换算归 SkyCoords、中天与可见性归 SkyObservation。
 */
class Sky2StatsRecorder {

    private var calls = 0L
    private var wrapped = 0L
    private var invalid = 0L
    private var visible = 0L
    private var transitsAbove = 0L
    private var altitudeSum = 0.0
    private var altitudeCount = 0L

    /** 上报一次坐标换算。 */
    fun recordConvert(r: CoordResult) {
        calls++
        wrapped += r.wrapped.toLong()
        invalid += r.invalid.toLong()
        val alt = r.horizon?.altDeg
        if (alt != null && !r.invalid) {
            altitudeSum += alt
            altitudeCount++
        }
    }

    /** 上报一次中天判定；高度进平均值，在地平之上计入支路。 */
    fun recordTransit(t: TransitResult) {
        calls++
        invalid += t.invalid.toLong()
        if (t.aboveHorizon) transitsAbove++
        if (!t.invalid) {
            altitudeSum += t.altitudeDeg
            altitudeCount++
        }
    }

    /** 上报一次可见性判定；可见支路与高度余量分别入账。 */
    fun recordVisibility(v: VisibilityResult) {
        calls++
        invalid += v.invalid.toLong()
        if (v.visible) visible++
        if (!v.invalid) {
            altitudeSum += v.altitudeDeg
            altitudeCount++
        }
    }

    /** 取当前画像快照；平均高度按有效判定摊，无判定返 0 不除零。 */
    fun snapshot(): Sky2Stats {
        val avg = if (altitudeCount == 0L) 0.0 else altitudeSum / altitudeCount
        return Sky2Stats(
            calls = calls,
            wrapped = wrapped,
            invalid = invalid,
            visible = visible,
            transitsAbove = transitsAbove,
            averageAltitude = avg,
        )
    }
}

/** 布尔痕迹转计数：true 记 1，false 记 0，保持累加口径统一。 */
private fun Boolean.toLong(): Long = if (this) 1L else 0L
