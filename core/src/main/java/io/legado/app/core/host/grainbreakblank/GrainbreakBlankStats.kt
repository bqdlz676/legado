package io.legado.app.core.host.grainbreakblank

/**
 * 六种兜底统计件：汇总承接总条数、兜底承接条数，以及六类情形各自落了多少批。
 * 为什么分情形计数：兜底不是一句"已处理"就够，要能看出是断料类居多还是越界类居多。
 */
data class GrainbreakBlankStats(
    val samples: Int,
    val recoveredSamples: Int,
    val failedSamples: Int,
    val emptyDisk: Int,
    val zeroLayer: Int,
    val negativeRpm: Int,
    val allNaN: Int,
    val overMax: Int,
    val underMin: Int
) {

    /** 快照方法：返回自身作为不可变读数；宿主累计变化后另取新快照。 */
    fun snapshot(): GrainbreakBlankStats = this

    companion object {
        /** 空态常量：尚无承接时的确定基线，对外不出现 null。 */
        val Empty: GrainbreakBlankStats = GrainbreakBlankStats(
            samples = 0,
            recoveredSamples = 0,
            failedSamples = 0,
            emptyDisk = 0,
            zeroLayer = 0,
            negativeRpm = 0,
            allNaN = 0,
            overMax = 0,
            underMin = 0
        )
    }
}
