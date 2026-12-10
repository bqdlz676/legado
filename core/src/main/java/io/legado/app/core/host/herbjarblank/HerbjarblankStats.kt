package io.legado.app.core.host.herbjarblank

/** 兜底统计快照：六类情形计数、已回落/待补计数、回落占比与情形分布表。 */
data class BlankStats(
    val sampleCount: Int,
    val recoveredCount: Int,
    val pendingCount: Int,
    val recoveredRatio: Double,
    val pendingRatio: Double,
    val byKind: Map<Int, Int>,
    val summary: List<BlankSummary>,
) {
    /** 快照出口：统计件不暴露内部可变结构，调用方拿到的是只读视图。 */
    fun snapshot(): BlankStats = this

    companion object {
        /** 空批次兜底：所有汇总值为确定零值，情形表为空表。 */
        val Empty = BlankStats(
            sampleCount = 0,
            recoveredCount = 0,
            pendingCount = 0,
            recoveredRatio = 0.0,
            pendingRatio = 0.0,
            byKind = emptyMap(),
            summary = emptyList(),
        )
    }
}

/** 兜底统计宿主：纯聚合，只依赖本包状态类型，不跨包引用。 */
class HerbjarblankStats {

    /** 汇总一批兜底结果；空列表直接返回 Empty，避免除零。 */
    fun summarize(fallbacks: List<BlankFallback>): BlankStats {
        if (fallbacks.isEmpty()) return BlankStats.Empty
        val recovered = fallbacks.count { it.recovered }
        val pending = fallbacks.count { !it.recovered }
        val tally = fallbacks.groupingBy { it.kind.code }.eachCount()
        val recoveredRatio = if (fallbacks.isEmpty()) 0.0 else recovered.toDouble() / fallbacks.size
        val pendingRatio = if (fallbacks.isEmpty()) 0.0 else pending.toDouble() / fallbacks.size
        val summary = summaries(fallbacks)
        return BlankStats(
            sampleCount = fallbacks.size,
            recoveredCount = recovered,
            pendingCount = pending,
            recoveredRatio = recoveredRatio,
            pendingRatio = pendingRatio,
            byKind = tally,
            summary = summary,
        )
    }

    /** 统计指定情形的兜底条数；空列表回落 0。 */
    fun countOfKind(fallbacks: List<BlankFallback>, kind: BlankKind): Int =
        fallbacks.count { it.kind == kind }

    /** 按目录顺序生成六类汇总：零批次的情形也保留，占比为零，保证六类齐全。 */
    fun summaries(fallbacks: List<BlankFallback>): List<BlankSummary> =
        BlankCatalog.ordered.map { kind ->
            val count = fallbacks.count { it.kind == kind }
            val ratio = if (fallbacks.isEmpty()) 0.0 else count.toDouble() / fallbacks.size
            BlankSummary(kind, count, ratio)
        }

    /** 取出所有待补（未回落）情形的原始快照，交回上层补录；无则空表。 */
    fun pendingRaw(fallbacks: List<BlankFallback>): List<List<Double>> =
        fallbacks.filter { !it.recovered }.map { it.rawSnapshot }

    /** 取出所有已回落情形的原始快照，留档复核；无则空表。 */
    fun recoveredRaw(fallbacks: List<BlankFallback>): List<List<Double>> =
        fallbacks.filter { it.recovered }.map { it.rawSnapshot }

    /** 待补情形去重后的种类数；全已回落时回落 0。 */
    fun pendingKinds(fallbacks: List<BlankFallback>): Int =
        fallbacks.filter { !it.recovered }.map { it.kind }.distinct().size

    /** 已回落批次占比；空列表回落 0.0，避免除零。 */
    fun recoveredRatio(fallbacks: List<BlankFallback>): Double {
        if (fallbacks.isEmpty()) return 0.0
        return fallbacks.count { it.recovered }.toDouble() / fallbacks.size
    }

    /** 空快照条数：原始参数位为 0 的兜底记录，供上层统计纯空录入。 */
    fun emptySnapshotCount(fallbacks: List<BlankFallback>): Int =
        fallbacks.count { it.rawSnapshot.isEmpty() }

    /** 待补批次占比：与已回落占比互补，和为 1；空列表回落 0.0。 */
    fun pendingRatio(fallbacks: List<BlankFallback>): Double {
        if (fallbacks.isEmpty()) return 0.0
        return fallbacks.count { !it.recovered }.toDouble() / fallbacks.size
    }
}
