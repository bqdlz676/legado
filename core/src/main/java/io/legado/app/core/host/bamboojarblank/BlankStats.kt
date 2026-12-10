package io.legado.app.core.host.bamboojarblank

/** 兜底批次汇总模型：故障分布、主导故障与正常态占比。 */
data class BlankBatchSummary(
    /** 条目总数。 */
    val totalCount: Int,
    /** 未触发兜底的条目数。 */
    val noneCount: Int,
    /** 触发兜底的条目数。 */
    val faultCount: Int,
    /** 占比最高的故障类型；无故障时为 NONE。 */
    val dominantFault: BlankFault,
    /** 正常态占比，0 到 1。 */
    val recoveryRatio: Double,
    /** 各故障类型计数表。 */
    val byFault: Map<BlankFault, Int>,
    /** 重度故障条数：空器形与全 NaN。 */
    val severeCount: Int,
    /** 中度故障条数：零底径与负高。 */
    val mediumCount: Int,
    /** 轻度故障条数：极巨与极微。 */
    val lightCount: Int,
    /** 返工优先级序列：重度在前、轻度在后，同级别按出现顺序。 */
    val priorityFaults: List<BlankFault>
)

/**
 * 兜底统计宿主：统计一批 BlankResult 的故障分布。
 * 适用条件：脏数据清洗前后对比；空清单返回零值汇总，不抛异常。
 */
object BlankStats {

    /** 主汇总入口：逐类计数，再算主导故障与正常态占比。 */
    fun summarize(results: List<BlankResult>): BlankBatchSummary {
        if (results.isEmpty()) {
            return BlankBatchSummary(
                totalCount = 0,
                noneCount = 0,
                faultCount = 0,
                dominantFault = BlankFault.NONE,
                recoveryRatio = 0.0,
                byFault = emptyMap(),
                severeCount = 0,
                mediumCount = 0,
                lightCount = 0,
                priorityFaults = emptyList()
            )
        }

        val byFault = BlankFault.entries.associateWith { fault ->
            results.count { it.fault == fault }
        }

        val noneCount = byFault[BlankFault.NONE] ?: 0
        val faultCount = results.size - noneCount
        val dominant = byFault.filterKeys { it != BlankFault.NONE }
            .maxByOrNull { it.value }
            ?.key ?: BlankFault.NONE
        val ratio = noneCount.toDouble() / results.size

        val severe = results.count { it.severity == BlankSeverity.SEVERE }
        val medium = results.count { it.severity == BlankSeverity.MEDIUM }
        val light = results.count { it.severity == BlankSeverity.LIGHT }

        // 返工序列：先排重度故障类型，再中度，再轻度；同级别按字典序稳定排列。
        val priorityFaults = BlankFault.entries.filter { fault ->
            fault != BlankFault.NONE && results.any { it.fault == fault }
        }.sortedBy { severityRank(it) }

        return BlankBatchSummary(
            totalCount = results.size,
            noneCount = noneCount,
            faultCount = faultCount,
            dominantFault = dominant,
            recoveryRatio = ratio.coerceIn(0.0, 1.0),
            byFault = byFault,
            severeCount = severe,
            mediumCount = medium,
            lightCount = light,
            priorityFaults = priorityFaults
        )
    }

    /** 故障严重度次序：0 最重，供返工排序稳定取用。 */
    private fun severityRank(fault: BlankFault): Int = when (fault) {
        BlankFault.EMPTY_FORM, BlankFault.ALL_NAN -> 0
        BlankFault.ZERO_BOTTOM, BlankFault.NEG_HEIGHT -> 1
        BlankFault.OVERSIZE, BlankFault.UNDERSIZE -> 2
        BlankFault.NONE -> 3
    }

    /** 筛出指定故障类型的条目；便于按类返工清洗。 */
    fun filterFault(results: List<BlankResult>, fault: BlankFault): List<BlankResult> =
        results.filter { it.fault == fault }

    /** 全部兜底条目（不含正常态）。 */
    fun listFaulted(results: List<BlankResult>): List<BlankResult> =
        results.filter { it.fault != BlankFault.NONE }

    /** 重度故障条目清单：优先回数据源补录。 */
    fun listSevere(results: List<BlankResult>): List<BlankResult> =
        results.filter { it.severity == BlankSeverity.SEVERE }

    /** 按严重度计数；供分级返工报表直接取用。 */
    fun countBySeverity(results: List<BlankResult>, severity: BlankSeverity): Int =
        results.count { it.severity == severity }

    /**
     * 返工队列：按严重度从重到轻排列，同级按故障类型稳定排序。
     * 正常态条目不入队；空输入返回空表。
     */
    fun retryQueue(results: List<BlankResult>): List<BlankResult> =
        results.filter { it.fault != BlankFault.NONE }.sortedWith(
            compareByDescending<BlankResult> { it.severity.ordinal }
                .thenBy { it.fault.name }
        )
}
