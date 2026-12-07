package io.legado.app.core.host.pulseform

// 统计件：只收可落库的标量与标签，不收集合；data class 自动带 copy/equals/hashCode，不手写
data class PulseformStats(
    val sampleCount: Int,
    val meanBeats: Double,
    val beatBandLabel: String,
    val dominantLevelLabel: String,
    val siteCun: Double,
    val siteGuan: Double,
    val siteChi: Double,
    val siteProfileCount: Int,
    val levelProfileCount: Int,
    val reportCount: Int,
    val valid: Boolean,
) {

    // 快照：当前状态原样留存，调用方拿到的是独立数据类副本口径
    fun snapshot(): PulseformStats = this

    companion object {
        // 空态统计：字段全零或默认，valid=false；非法案与 Reset 后都回退到这里
        val Empty = PulseformStats(
            sampleCount = 0,
            meanBeats = 0.0,
            beatBandLabel = BeatBand.MID.label,
            dominantLevelLabel = PulseLevel.ZHONG.label,
            siteCun = 0.0,
            siteGuan = 0.0,
            siteChi = 0.0,
            siteProfileCount = 0,
            levelProfileCount = 0,
            reportCount = 0,
            valid = false,
        )
    }
}

// 状态转统计：三部缺组补 0.0；valid 只认错误码 OK，其余码一律记无效
internal fun PulseformState.toStats(): PulseformStats = PulseformStats(
    sampleCount = readingCount,
    meanBeats = meanBeats,
    beatBandLabel = beatBand.label,
    dominantLevelLabel = dominantLevel.label,
    siteCun = siteMeanValue[PulseSite.CUN] ?: 0.0,
    siteGuan = siteMeanValue[PulseSite.GUAN] ?: 0.0,
    siteChi = siteMeanValue[PulseSite.CHI] ?: 0.0,
    siteProfileCount = siteProfiles.size,
    levelProfileCount = levelProfiles.size,
    reportCount = reports.size,
    valid = error == PulseformError.OK,
)
