package io.legado.app.core.host.oilpaperumbrellaform

/**
 * 形制统计快照。
 * 累计样本数、成功/失败数、面积合计与极值、用纸合计与极值。
 * data class 自带 copy/equals/hashCode，不手写，避免与字段漂移。
 */
data class FormStats(
    val samples: Int,
    val okCount: Int,
    val failCount: Int,
    val totalArea: Double,
    val totalPaperCount: Int,
    val maxPaperCount: Int,
    val minArea: Double,
    val maxArea: Double,
    val minPaperCount: Int,
) {
    /** 快照：当前对象即不可变快照，原样返回。 */
    fun snapshot(): FormStats = this

    /** 成功率：无样本时记 0，避免除零；上层可据此区分空态与失败态。 */
    val successRate: Double
        get() = if (samples == 0) 0.0 else okCount.toDouble() / samples

    /** 平均用纸：无样本时记 0。 */
    val averagePaper: Double
        get() = if (samples == 0) 0.0 else totalPaperCount.toDouble() / samples

    /** 平均面积：只按成功样本口径在调用侧折算；此处给全样本平均值，无样本记 0。 */
    val averageArea: Double
        get() = if (samples == 0) 0.0 else totalArea / samples

    /** 面积极差：无样本记 0。 */
    val areaRange: Double
        get() = if (samples == 0) 0.0 else maxArea - minArea

    /** 用纸极差：无样本记 0。 */
    val paperRange: Int
        get() = if (samples == 0) 0 else maxPaperCount - minPaperCount

    companion object {
        /** 空态缺省：全零确定对象，禁止 null。 */
        val Empty = FormStats(0, 0, 0, 0.0, 0, 0, 0.0, 0.0, 0)
    }
}
