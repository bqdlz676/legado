package io.legado.app.core.host.acupointblank

// 统计件：归类标签、尺寸、分类计数与兜底剂量落标量；清洗条目明细留在状态里
data class AcupointblankStats(
    val kindLabel: String,
    val sampleSize: Int,
    val normalizedSize: Int,
    val nanCount: Int,
    val hugeCount: Int,
    val tinyCount: Int,
    val zeroCount: Int,
    val finiteCount: Int,
    val nonFiniteCount: Int,
    val normalizedMin: Double,
    val normalizedMax: Double,
    val normalizedRange: Double,
    val distinctCount: Int,
    val entryCount: Int,
    val doseReasonLabel: String,
    val fallbackDose: Double,
    val valid: Boolean,
) {

    fun snapshot(): AcupointblankStats = this

    companion object {
        val Empty = AcupointblankStats(
            kindLabel = BlankKind.EMPTY_SEQUENCE.label,
            sampleSize = 0,
            normalizedSize = 0,
            nanCount = 0,
            hugeCount = 0,
            tinyCount = 0,
            zeroCount = 0,
            finiteCount = 0,
            nonFiniteCount = 0,
            normalizedMin = 0.0,
            normalizedMax = 0.0,
            normalizedRange = 0.0,
            distinctCount = 0,
            entryCount = 0,
            doseReasonLabel = DoseReason.OK.label,
            fallbackDose = 0.0,
            valid = false,
        )
    }
}

// 状态转统计：valid 只认 OK 码；空态各字段取默认值，不出 null
internal fun BlankState.toStats(): AcupointblankStats = AcupointblankStats(
    kindLabel = kind.label,
    sampleSize = sampleSize,
    normalizedSize = normalized.size,
    nanCount = nanCount,
    hugeCount = hugeCount,
    tinyCount = tinyCount,
    zeroCount = zeroCount,
    finiteCount = finiteCount,
    nonFiniteCount = nonFiniteCount,
    normalizedMin = normalizedMin,
    normalizedMax = normalizedMax,
    normalizedRange = normalizedRange,
    distinctCount = distinctCount,
    entryCount = entryCount,
    doseReasonLabel = doseReport.reason.label,
    fallbackDose = fallbackDose,
    valid = error == BlankError.OK,
)
