package io.legado.app.core.host.progressmerge.record

/** 被剔除记录的原因封闭集合；每条剔除都归入其一，留痕可对账。 */
enum class FilterReason {
    /** bookId trim 后为空。 */
    BlankBook,

    /** deviceId trim 后为空。 */
    BlankDevice,

    /** 章序为负。 */
    NegativeChapter,

    /** 字符下标为负。 */
    NegativeOffset,

    /** 时刻超前 nowMs 超出未来容差。 */
    FutureStamped,

    /** 时刻早于保留窗口下界（过期记录）。 */
    Expired,
}

/** 一条被剔除记录的留痕条目：记录原样 + 原因，供上层对账与观测。 */
data class RejectedRecord(
    val record: ProgressRecord,
    val reason: FilterReason,
)

/** 过滤结果：保留集 + 剔除留痕；两表均为只读快照。 */
data class FilterResult(
    val kept: List<ProgressRecord>,
    val dropped: List<RejectedRecord>,
) {
    /** 保留集中属于某书的记录；未命中返回空表。 */
    fun keptFor(bookId: String): List<ProgressRecord> =
        kept.filter { it.normalizedBookId == bookId.trim() }

    val keptCount: Int get() = kept.size
    val droppedCount: Int get() = dropped.size
}

/**
 * 记录过滤器：剔除非法与过期记录，剔除项逐条留痕。纯 JVM，nowMs 由入参注入。
 *
 * 判定优先级（自上而下，命中即止）：BlankBook → BlankDevice → NegativeChapter →
 * NegativeOffset → FutureStamped → Expired；全部通过才进入 kept。
 */
class RecordFilter(
    private val futureToleranceMs: Long = FUTURE_TOLERANCE_MS,
) {

    /**
     * 过滤一批记录。
     *
     * @param records 待过滤记录。
     * @param nowMs 当前基准时刻（毫秒，入参注入）。
     * @param retentionMs 保留窗口长度（毫秒）；<=0 表示不做过期剔除（仅剔非法 / 未来件）。
     */
    fun filter(
        records: List<ProgressRecord>,
        nowMs: Long,
        retentionMs: Long = DEFAULT_RETENTION_MS,
    ): FilterResult {
        val kept = mutableListOf<ProgressRecord>()
        val dropped = mutableListOf<RejectedRecord>()
        for (r in records) {
            val reason = judge(r, nowMs, retentionMs)
            if (reason == null) kept.add(r) else dropped.add(RejectedRecord(r, reason))
        }
        return FilterResult(kept.toList(), dropped.toList())
    }

    private fun judge(r: ProgressRecord, nowMs: Long, retentionMs: Long): FilterReason? {
        if (r.normalizedBookId.isEmpty()) return FilterReason.BlankBook
        if (r.deviceId.trim().isEmpty()) return FilterReason.BlankDevice
        if (r.chapter < 0) return FilterReason.NegativeChapter
        if (r.charOffset < 0) return FilterReason.NegativeOffset
        if (r.updatedAtMs > nowMs + futureToleranceMs) return FilterReason.FutureStamped
        if (retentionMs > 0 && r.updatedAtMs < nowMs - retentionMs) return FilterReason.Expired
        return null
    }

    companion object {
        /** 未来时刻容差：5 分钟（与进度守卫同口径；本包独立声明，不引用既有件）。 */
        const val FUTURE_TOLERANCE_MS: Long = 5L * 60L * 1000L

        /** 默认保留窗口：7 天；超出窗口的旧记录按过期剔除。 */
        const val DEFAULT_RETENTION_MS: Long = 7L * 24L * 60L * 60L * 1000L
    }
}
