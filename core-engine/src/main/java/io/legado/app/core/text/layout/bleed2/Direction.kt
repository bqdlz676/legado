package io.legado.app.core.text.layout.bleed2

/**
 * 纸纤维走向与椭圆洇核两轴。
 *
 * 口径：
 *  - 角度归到 [0,180)，合法区间内标 [normalized]；
 *  - 越出范围先归一，标 [clamped]；
 *  - 非有限判 [invalid] 归 0 标 [assumed]；
 *  - 椭圆长轴沿纤维方向 = 半径 ×1，短轴垂直方向 = 半径 ×0.6。
 */
data class DirectionResult(
    val angleDeg: Double,
    val longAxisPx: Double,
    val shortAxisPx: Double,
    val invalid: Boolean,
    val normalized: Boolean,
    val clamped: Boolean,
    val assumed: Boolean,
) {
    companion object {
        /** 纤维方向周期：纸纹正反同向，180° 归一回环。 */
        const val PERIOD_DEG: Double = 180.0
        /** 短轴 / 长轴比：垂直纤维方向洇得窄。 */
        const val SHORT_AXIS_RATIO: Double = 0.6

        /**
         * @param grainAngleDeg 纤维走向角（度）。
         * @param radiusPx 洇散半径；非有限或负值兜底 0。
         */
        fun direction(grainAngleDeg: Double, radiusPx: Double): DirectionResult {
            if (!grainAngleDeg.isFinite()) {
                return DirectionResult(
                    angleDeg = 0.0,
                    longAxisPx = 0.0,
                    shortAxisPx = 0.0,
                    invalid = true,
                    normalized = false,
                    clamped = false,
                    assumed = true,
                )
            }

            val outOfRange = grainAngleDeg < 0.0 || grainAngleDeg >= PERIOD_DEG
            val angle = ((grainAngleDeg % PERIOD_DEG) + PERIOD_DEG) % PERIOD_DEG
            val r = if (!radiusPx.isFinite() || radiusPx < 0.0) 0.0 else radiusPx

            return DirectionResult(
                angleDeg = angle,
                longAxisPx = r,
                shortAxisPx = r * SHORT_AXIS_RATIO,
                invalid = false,
                normalized = !outOfRange,
                clamped = outOfRange,
                assumed = false,
            )
        }
    }
}
