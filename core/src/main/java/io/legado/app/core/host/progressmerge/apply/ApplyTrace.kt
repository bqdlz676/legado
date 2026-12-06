package io.legado.app.core.host.progressmerge.apply

/** 单条写回留痕。 */
data class TraceEntry(
    val bookId: String,
    val deviceId: String,
    val appliedAtMs: Long,
    val ok: Boolean,
    val reason: String,
)

/**
 * 写回留痕表（不可变值语义：[record] 返回新实例，不就地改；nowMs 由入参注入）。
 */
data class ApplyTrace(
    val entries: List<TraceEntry> = emptyList(),
) {
    /** 成功条数。 */
    val successCount: Int get() = entries.count { it.ok }

    /** 失败条数。 */
    val failureCount: Int get() = entries.count { !it.ok }

    /** 追加一条留痕，返回新实例；原实例不变。 */
    fun record(
        bookId: String,
        deviceId: String,
        ok: Boolean,
        reason: String,
        nowMs: Long,
    ): ApplyTrace = ApplyTrace(
        entries + TraceEntry(bookId.trim(), deviceId, nowMs, ok, reason),
    )

    /** 只读快照；外部改返回值不回写内部。 */
    fun snapshot(): List<TraceEntry> = entries.toList()

    companion object {
        /** 空留痕表：monoid 单位元。 */
        val Empty: ApplyTrace = ApplyTrace()
    }
}
