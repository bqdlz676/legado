package io.legado.app.core.host.herbstep

// 统计件：五阶计数落成五个标量，另留均值、极差与条目数；data class 不手写 copy/equals/hashCode
data class HerbStepStats(
    val sampleCount: Int,
    val meanIntensity: Double,
    val minIntensity: Double,
    val maxIntensity: Double,
    val spread: Double,
    val meanRank: Double,
    val tierLabel: String,
    val entryCount: Int,
    val profileCount: Int,
    val bandCount: Int,
    val reportCount: Int,
    val countJun: Int,
    val countMeng: Int,
    val countPing: Int,
    val countHuan: Int,
    val countHe: Int,
    val valid: Boolean,
) {

    // 快照：原样留存当前统计；调用方拿到数据类副本口径
    fun snapshot(): HerbStepStats = this

    companion object {
        val Empty = HerbStepStats(
            sampleCount = 0,
            meanIntensity = 0.0,
            minIntensity = 0.0,
            maxIntensity = 0.0,
            spread = 0.0,
            meanRank = 0.0,
            tierLabel = HerbStepTier.HE.label,
            entryCount = 0,
            profileCount = 0,
            bandCount = 0,
            reportCount = 0,
            countJun = 0,
            countMeng = 0,
            countPing = 0,
            countHuan = 0,
            countHe = 0,
            valid = false,
        )
    }
}

// 状态转统计：各阶缺组补 0；valid 只认 OK 码
internal fun HerbStepState.toStats(): HerbStepStats = HerbStepStats(
    sampleCount = itemCount,
    meanIntensity = meanIntensity,
    minIntensity = minIntensity,
    maxIntensity = maxIntensity,
    spread = spread,
    meanRank = meanRank,
    tierLabel = tier.label,
    entryCount = entries.size,
    profileCount = tierProfiles.size,
    bandCount = bands.size,
    reportCount = reports.size,
    countJun = tierCounts[HerbStepTier.JUN] ?: 0,
    countMeng = tierCounts[HerbStepTier.MENG] ?: 0,
    countPing = tierCounts[HerbStepTier.PING] ?: 0,
    countHuan = tierCounts[HerbStepTier.HUAN] ?: 0,
    countHe = tierCounts[HerbStepTier.HE] ?: 0,
    valid = error == HerbStepError.OK,
)
