package io.legado.app.core.a2.csv2

/**
 * 分隔文档画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「引用字段几个、跨行字段几个、补齐行几行、
 * 表头是否检出」，混在一个字段总数里无法定位解析支路。
 *
 * @param rounds 解析轮次
 * @param recordCount 记录条数
 * @param fieldCount 字段总数
 * @param quotedCount 引号包裹字段数
 * @param multilineCount 字段内换行字段数
 * @param paddedCount 因列数不齐被补齐的记录数
 * @param assumedCount 推定态条目数
 * @param clampedCount 钳制态条目数
 * @param invalidCount 非法态条目数
 * @param headerDetectedCount 检出表头的文档数
 */
data class CsvStats2(
    val rounds: Int,
    val recordCount: Int,
    val fieldCount: Int,
    val quotedCount: Int,
    val multilineCount: Int,
    val paddedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val headerDetectedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: CsvStats2 = CsvStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            recordCount: Int,
            fieldCount: Int,
            quotedCount: Int,
            multilineCount: Int,
            paddedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            headerDetectedCount: Int,
        ): CsvStats2 = CsvStats2(
            rounds = rounds,
            recordCount = recordCount,
            fieldCount = fieldCount,
            quotedCount = quotedCount,
            multilineCount = multilineCount,
            paddedCount = paddedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            headerDetectedCount = headerDetectedCount,
        )
    }
}

/**
 * 可变累加器：文档与记录回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class CsvStats2Recorder {

    private var rounds = 0
    private var recordCount = 0
    private var fieldCount = 0
    private var quotedCount = 0
    private var multilineCount = 0
    private var paddedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var headerDetectedCount = 0

    /** 上报一篇文档回执。 */
    fun recordDoc(doc: CsvDoc2) {
        rounds++
        recordCount += doc.records.size
        fieldCount += doc.records.sumOf { it.fields.size }
        quotedCount += doc.records.sumOf { rec -> rec.fields.count { it.quoted } }
        multilineCount += doc.multilineFields
        paddedCount += doc.records.count { it.padded }
        assumedCount += doc.records.flatMap { it.fields }.count { it.mark == Mark2.ASSUMED }
        clampedCount += doc.records.flatMap { it.fields }.count { it.mark == Mark2.CLAMPED }
        if (doc.mark == Mark2.INVALID) invalidCount++
        if (doc.headerDetected) headerDetectedCount++
    }

    /** 上报单条记录回执。 */
    fun recordRecord(record: CsvRecord2) {
        rounds++
        fieldCount += record.fields.size
        paddedCount += if (record.padded) 1 else 0
        when (record.mark) {
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
            Mark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CsvStats2 = CsvStats2.snapshot(
        rounds = rounds,
        recordCount = recordCount,
        fieldCount = fieldCount,
        quotedCount = quotedCount,
        multilineCount = multilineCount,
        paddedCount = paddedCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        headerDetectedCount = headerDetectedCount,
    )
}
