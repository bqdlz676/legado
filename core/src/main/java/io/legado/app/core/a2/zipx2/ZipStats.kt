package io.legado.app.core.a2.zipx2

/**
 * 压缩包统计只读快照：条目总数，unsafe / oversized / mismatch 三类标记计数，
 * 外加平均条目大小。不可变一帧，对账不读到半更新数字。
 */
data class ZipStats(
    val entries: Long,
    val unsafe: Long,
    val oversized: Long,
    val mismatch: Long,
    val avgSize: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: ZipStats = ZipStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：条目装配后就地记 unsafe / oversized，选取核对后记 mismatch。
 * 平均大小在快照时由大小总和除以条目数得出；空样本返 0.0，不做除零。
 */
class ZipStatsRecorder {

    private var entries = 0L
    private var unsafe = 0L
    private var oversized = 0L
    private var mismatch = 0L
    private var sizeSum = 0L

    /** 记录一条装配后的条目；[picked] 可选，选取结果带来时一并记 mismatch。 */
    fun record(entry: ZipEntry, picked: PickedEntry? = null) {
        entries++
        if (entry.unsafe) unsafe++
        if (entry.oversized) oversized++
        if (picked != null && picked.mismatch) mismatch++
        sizeSum += entry.size.coerceAtLeast(0L)
    }

    /** 取当前计数只读快照；平均大小按字节计，空样本为 0.0。 */
    fun snapshot(): ZipStats {
        val average = if (entries == 0L) 0.0 else sizeSum.toDouble() / entries
        return ZipStats(
            entries = entries,
            unsafe = unsafe,
            oversized = oversized,
            mismatch = mismatch,
            avgSize = average,
        )
    }
}
