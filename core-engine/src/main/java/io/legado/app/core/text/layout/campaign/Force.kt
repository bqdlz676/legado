package io.legado.app.core.text.layout.campaign

/**
 * 已归一化的一支部队：人数、基速、给养天数、士气都落到可推演口径。
 *
 * @property troops 可用兵员；≤0 视为无兵，推演整段跳过。
 * @property speedBaseKmPerDay 常行日行基速（公里/日），折减前的基准。
 * @property supplyDays 自带给养可支撑的天数；<0 归 0。
 * @property morale 士气，收口在 0..100。
 */
data class TroopForce(
    val troops: Int,
    val speedBaseKmPerDay: Double,
    val supplyDays: Int,
    val morale: Int,
)

/**
 * 部队输入裁决回执。
 *
 * @property force 归一化后的部队；[invalid] 为真时为 null。
 * @property invalid 兵员 ≤0：无兵无从推演，整段跳过。
 * @property assumed 基速非法（≤0），按步兵常行二十里推定 20 公里/日。
 * @property clamped 给养天数或士气越界，已钳到边界。
 */
data class ForceResult(
    val force: TroopForce?,
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
)

/**
 * 部队输入裁决：坏兵员直接作废，其余越界值按保守口径收口并留痕。
 *
 * 为什么基速非法回 20 而不是 0：零速会把整段行军压成不动，行程表直接失真；
 * 借步兵常行二十里的常例推定，宁可慢一点也不编出快马日程。
 */
object Force {

    /** 基速非法时的推定日行里程：步兵常行二十里，取 20 公里/日。 */
    const val ASSUMED_SPEED: Double = 20.0

    /** 士气下界。 */
    const val MORALE_MIN: Int = 0

    /** 士气上界。 */
    const val MORALE_MAX: Int = 100

    fun resolve(
        troops: Int,
        speedBaseKmPerDay: Double,
        supplyDays: Int,
        morale: Int,
    ): ForceResult {
        // 无兵无从推演：不进入后续逐日循环，避免拿空队伍算出行程。
        if (troops <= 0) {
            return ForceResult(force = null, invalid = true, assumed = false, clamped = false)
        }

        var assumed = false
        var clamped = false

        val speed = if (speedBaseKmPerDay <= 0.0) {
            assumed = true
            ASSUMED_SPEED
        } else {
            speedBaseKmPerDay
        }

        val supply = if (supplyDays < 0) {
            clamped = true
            0
        } else {
            supplyDays
        }

        if (morale !in MORALE_MIN..MORALE_MAX) clamped = true
        val moraleValue = morale.coerceIn(MORALE_MIN, MORALE_MAX)

        return ForceResult(
            force = TroopForce(troops, speed, supply, moraleValue),
            invalid = false,
            assumed = assumed,
            clamped = clamped,
        )
    }
}
