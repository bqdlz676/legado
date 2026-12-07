package io.legado.app.core.host.loomstep

/**
 * 烧成分段统计只读快照。
 *
 * 口径：counts 五段依次为预热 / 氧化 / 还原 / 保温 / 冷却；shares 为各段占比，
 * 分母为总条数，空序列不做除法；dominant 取计数最高段，同计数归下标较小段；
 * coverage 标记五段是否出现过；crossBandCount 为相邻采样落段不同的跳变次数；
 * errorCode 为 0 表示本趟分段收口正常。
 */
data class LoomStepStats(
    val total: Int = 0,
    val counts: List<Int> = emptyList(),
    val shares: List<Double> = emptyList(),
    val coverage: List<Boolean> = emptyList(),
    val missedBands: List<Int> = emptyList(),
    val dominant: Int = -1,
    val dominantShare: Double = 0.0,
    val fullCoverage: Boolean = false,
    val crossBandCount: Int = 0,
    val minTemp: Double = 0.0,
    val maxTemp: Double = 0.0,
    val meanTemp: Double = 0.0,
    val runCount: Int = 0,
    val runBands: List<Int> = emptyList(),
    val runLengths: List<Int> = emptyList(),
    val longestRunBand: Int = -1,
    val longestRunLength: Int = 0,
    val boundaryHits: List<Int> = emptyList(),
    val dominantLabel: String = "",
    val bandMeans: List<Double> = emptyList(),
    val bandMaxes: List<Double> = emptyList(),
    val ascending: Boolean = false,
    val descending: Boolean = false,
    val coveredBandCount: Int = 0,
    val avgShare: Double = 0.0,
    val coverageRatio: Double = 0.0,
    val longestRunLabel: String = "",
    val coveredLabels: List<String> = emptyList(),
    val errorCode: Int = 0
) {

    /** 只读快照：键名稳定，供后续接线观测打点；列表字段全非空，不出现 null 占位。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "total" to total,
        "counts" to counts,
        "shares" to shares,
        "coverage" to coverage,
        "missedBands" to missedBands,
        "dominant" to dominant,
        "dominantShare" to dominantShare,
        "fullCoverage" to fullCoverage,
        "crossBandCount" to crossBandCount,
        "minTemp" to minTemp,
        "maxTemp" to maxTemp,
        "meanTemp" to meanTemp,
        "runCount" to runCount,
        "runBands" to runBands,
        "runLengths" to runLengths,
        "longestRunBand" to longestRunBand,
        "longestRunLength" to longestRunLength,
        "boundaryHits" to boundaryHits,
        "dominantLabel" to dominantLabel,
        "bandMeans" to bandMeans,
        "bandMaxes" to bandMaxes,
        "ascending" to ascending,
        "descending" to descending,
        "coveredBandCount" to coveredBandCount,
        "avgShare" to avgShare,
        "coverageRatio" to coverageRatio,
        "longestRunLabel" to longestRunLabel,
        "coveredLabels" to coveredLabels,
        "errorCode" to errorCode
    )

    /** 一行可读摘要：观测打点与日志层只读此串，不回拆 stats 字段。 */
    fun describe(): String =
        "total=$total dominant=$dominant full=$fullCoverage cross=$crossBandCount"

    companion object {

        /** 空统计：全零空表，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LoomStepStats = LoomStepStats()

        /** 段数固定为五：预热 / 氧化 / 还原 / 保温 / 冷却。 */
        const val BAND_COUNT: Int = 5

        /** 错误码：序列为空，段边界无对象可落。 */
        const val CODE_EMPTY: Int = 1

        /** 错误码：温度含非有限值（NaN / 正负无穷）。 */
        const val CODE_NONFINITE: Int = 2

        /** 错误码：温度低于绝对零度，物理上不成立。 */
        const val CODE_OUTOFRANGE: Int = 3

        /** 段边界：预热上限、氧化上限、还原上限、保温上限；边界值归右段（等值归属写死）。 */
        val BOUNDARIES: List<Double> = listOf(200.0, 500.0, 800.0, 1000.0)

        /** 五段名称，下标与 counts / coverage 逐位对齐。 */
        val LABELS: List<String> = listOf("预热", "氧化", "还原", "保温", "冷却")

        /** 温度下限：绝对零度，低于此值不成立。 */
        const val MIN_TEMP: Double = -273.15
    }
}
