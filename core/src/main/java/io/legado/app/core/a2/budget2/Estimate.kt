package io.legado.app.core.a2.budget2

/**
 * 字段类型及静态可估字节数。
 *
 * 为什么基本类型按 JVM 栈槽宽度给值：布尔/字节占 1、字符/短整占 2、
 * 整型/浮点占 4、长整/双精占 8；引用按 64 位指针 8 计。UNKNOWN 不进已知字节，
 * 由估算器按上限值单独计并说明原因。
 */
enum class FieldType(val knownBytes: Int) {
    BOOLEAN(1),
    BYTE(1),
    CHAR(2),
    SHORT(2),
    INT(4),
    FLOAT(4),
    LONG(8),
    DOUBLE(8),
    REFERENCE(8),
    UNKNOWN(0),
}

/** 待估算字段：名 + 类型；名字只供对账回源，不参与体积计算。 */
data class Field(val name: String, val type: FieldType)

/**
 * 单次估算回执：已知类型字节合计、未知字段数、计入上限后的总字节、未知原因说明。
 *
 * 为什么原因随回执带出：上层拿到未知占比时需要知道「为什么估不准」，
 * 而不是反过来翻源码猜口径；说明写在结果里，对账与接线都能回源。
 */
data class EstimateResult(
    val knownBytes: Long,
    val unknownFields: Long,
    val totalBytes: Long,
    val unknownReason: String?,
)

/**
 * 对象体积估算：按字段类型字节数累加；不可估类型标 unknown，按上限值计入。
 *
 * 为什么引用/集合/字符串归 UNKNOWN：它们的堆体积依赖运行时内容（字符串长度、
 * 集合容量、挂接对象图），静态枚举测不出来；若按 0 计会低估并撑爆预算，
 * 故按指针上限保守计入，并在回执里写明这是保守口径而非实测值。
 */
class Estimator {

    private var estimates = 0L
    private var unknown = 0L
    private var accumulatedBytes = 0L

    /** 估算一组字段的体积；估算次数与未知计数累计入账。 */
    fun estimate(fields: List<Field>): EstimateResult {
        estimates++
        var knownBytes = 0L
        var unknownFields = 0L
        for (field in fields) {
            if (field.type == FieldType.UNKNOWN) {
                unknownFields++
            } else {
                knownBytes += field.type.knownBytes
            }
        }
        val totalBytes = knownBytes + unknownFields * UNKNOWN_CEILING_BYTES
        unknown += unknownFields
        accumulatedBytes += totalBytes
        val reason = if (unknownFields > 0) UNKNOWN_REASON else null
        return EstimateResult(knownBytes, unknownFields, totalBytes, reason)
    }

    /** 取估算侧计数只读快照；淘汰与非法计数归 Cap 侧，此处归零。 */
    fun snapshot(): BudgetStats = BudgetStats(
        estimates = estimates,
        trimmed = 0L,
        unknown = unknown,
        invalid = 0L,
        totalBytes = accumulatedBytes,
    )

    companion object {
        /** 未知类型每字段计入的字节上限：64 位指针宽度，保守留足引用槽位。 */
        const val UNKNOWN_CEILING_BYTES: Long = 8L

        /** 未知口径说明：随回执带出，解释为什么按上限值而不是实测值计。 */
        const val UNKNOWN_REASON: String =
            "引用/集合/字符串的堆体积依赖运行时内容，静态枚举无法测量；" +
                "按每字段 8 字节指针上限保守计入，避免低估撑爆预算"
    }
}
