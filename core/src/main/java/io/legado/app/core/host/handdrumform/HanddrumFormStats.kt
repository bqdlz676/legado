package io.legado.app.core.host.handdrumform

/**
 * 形制宿主统计快照：计数、累计面积容积与最近一次结果留痕。
 * 为什么用 data class：相等性与拷贝由编译器生成，统计件不手写 copy/equals/hashCode，避免漏改字段。
 */
data class HanddrumFormStats(
    val submitted: Int,    // 进入计算路径的规格数（含降级）
    val accepted: Int,    // 落 Ready 的条数
    val degraded: Int,    // 落 Degraded 的条数
    val rejected: Int,    // 落 Failed 的条数
    val totalAreaMm2: Double,      // 累计蒙皮面积，便于批次用料估算
    val totalVolumeMm3: Double,     // 累计鼓腔容积
    val lastAreaMm2: Double,      // 最近一次蒙皮面积，无结果记 NaN
    val lastVolumeMm3: Double,     // 最近一次鼓腔容积，无结果记 NaN
    val lastUnitTension: Double   // 最近一次单位张力，无结果记 NaN
) {
    /** 快照即自身：统计件不做二次加工，外部读到的就是宿主当前值。 */
    fun snapshot(): HanddrumFormStats = this

    /** 通过率：Ready 占已收口条数之比；无记录记零，不除零。 */
    fun acceptanceRate(): Double = if (submitted + rejected == 0) 0.0 else
        accepted.toDouble() / (submitted + rejected).toDouble()

    /** 降级率：Degraded 占已收口条数之比；无记录记零。 */
    fun degradeRate(): Double = if (submitted + rejected == 0) 0.0 else
        degraded.toDouble() / (submitted + rejected).toDouble()

    /** 拒绝率：Failed 占全部提交之比；无记录记零。 */
    fun rejectRate(): Double = if (submitted + rejected == 0) 0.0 else
        rejected.toDouble() / (submitted + rejected).toDouble()

    /** 平均蒙皮面积：累计面积除以已收口条数；无记录记零，不除零。 */
    fun averageArea(): Double = if (submitted == 0) 0.0 else totalAreaMm2 / submitted.toDouble()

    /** 平均鼓腔容积：累计容积除以已收口条数；无记录记零。 */
    fun averageVolume(): Double = if (submitted == 0) 0.0 else totalVolumeMm3 / submitted.toDouble()

    /** 可用结果合计：Ready 加 Degraded，供面板判断有多少条可参考。 */
    fun readyTotal(): Int = accepted + degraded

    companion object {
        /** 空态：计数全零，累计与最近结果记 NaN，不用 null 占位。 */
        val Empty = HanddrumFormStats(0, 0, 0, 0, 0.0, 0.0, Double.NaN, Double.NaN, Double.NaN)
    }
}
