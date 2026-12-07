package io.legado.app.core.host.oilpressform

/**
 * 形制推算统计件：只承载可序列化的汇总数值，不手写 copy / equals / hashCode。
 * 为什么单独成件：宿主内部计数与对外快照分离，界面层拿到的是不可变 data class，
 * 不会随宿主后续提交被悄悄改写。
 */
data class OilpressformStats(
    val submissions: Int,
    val validCount: Int,
    val rejectedCount: Int,
    val totalBatchKg: Double,
    val bestYieldRate: Double,
    val maxPressureKpa: Double,
    val maxBatchKg: Double,
    val averageBatchKg: Double,
    val lastError: FormError?,
    val snapshotAtMs: Long
) {
    /** 产出当前快照本身：data class 已不可变，snapshot 即自身，便于调用方统一口径取数。 */
    fun snapshot(): OilpressformStats = this

    /** 有效提交占比：合法提交 / 总提交；总提交为零时取 0.0，避免除零。 */
    fun validRatio(): Double {
        if (submissions <= 0) return 0.0
        return validCount.toDouble() / submissions.toDouble()
    }

    /** 拒绝占比：非法提交 / 总提交；总提交为零时取 0.0。 */
    fun rejectedRatio(): Double {
        if (submissions <= 0) return 0.0
        return rejectedCount.toDouble() / submissions.toDouble()
    }

    companion object {
        /** 空统计：尚未发生任何提交时使用，计数全零、错误为空、时间戳为 0。 */
        val Empty: OilpressformStats = OilpressformStats(
            submissions = 0,
            validCount = 0,
            rejectedCount = 0,
            totalBatchKg = 0.0,
            bestYieldRate = 0.0,
            maxPressureKpa = 0.0,
            maxBatchKg = 0.0,
            averageBatchKg = 0.0,
            lastError = null,
            snapshotAtMs = 0L
        )
    }
}
