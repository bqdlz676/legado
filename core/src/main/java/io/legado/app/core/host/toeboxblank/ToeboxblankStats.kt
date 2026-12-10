package io.legado.app.core.host.toeboxblank

/**
 * 六种兜底统计：汇总一批解析结果的修复率与各情形计数。
 * 为什么统计独立成类：Host 只做单条兜底，批次口径（修复率分母、情形分布）在此集中约束。
 * 适用条件：空列表返回零值统计，禁止除零、禁止抛异常。
 */
class ToeboxblankStats {

    /** 批次汇总记录：分布表为空时兜底空 Map。 */
    data class BlankSummary(
        val total: Int,
        val repairedCount: Int,
        val repairRate: Double,
        val caseDistribution: Map<String, Int>
    )

    /**
     * 汇总一批兜底结果。
     * 为什么修复率分母为总条数：坏输入占比是上游采集质量的直接信号，不能只在修复项内部算。
     */
    fun summarize(results: List<BlankResult>): BlankSummary {
        val total = results.size
        val repaired = results.count { it.repaired }
        val repairRate = if (total == 0) 0.0 else repaired.toDouble() / total
        val distribution = results.groupingBy { it.case.code }.eachCount()
        return BlankSummary(
            total = total,
            repairedCount = repaired,
            repairRate = repairRate,
            caseDistribution = distribution
        )
    }

    /**
     * 统计指定情形的条数。
     * 为什么单独暴露：验收要逐个核对六类兜底是否都被触发过，按情形取数最直接。
     */
    fun countCase(results: List<BlankResult>, target: BlankCase): Int =
        results.count { it.case == target }

    /**
     * 兜底值合法性自检：所有被修复的结果，标量必须仍在合法区间内。
     * 为什么放在 Stats：批次回放时批量复核兜底口径，避免默认值漂移出区间。
     */
    fun repairedValuesValid(results: List<BlankResult>): Boolean = results.all { result ->
        result.lengthMm in ToeboxblankBounds.LENGTH_MIN..ToeboxblankBounds.LENGTH_MAX &&
            result.widthMm in ToeboxblankBounds.WIDTH_MIN..ToeboxblankBounds.WIDTH_MAX &&
            result.girthMm in ToeboxblankBounds.GIRTH_MIN..ToeboxblankBounds.GIRTH_MAX
    }

    /**
     * 正常记录占比：未被修复的条目比例，供评估采集质量。
     * 适用条件：空列表返回 0.0。
     */
    fun pristineRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val pristine = results.count { !it.repaired }
        return pristine.toDouble() / results.size
    }

    /**
     * 坏情形条目数：六类坏输入合计，与修复计数互为印证。
     * 为什么单列：repaired 标记可能被上游误置，情形码计数是独立复核口径。
     */
    fun badCaseCount(results: List<BlankResult>): Int =
        results.count { it.case != BlankCase.OK }

    /**
     * 是否出现过任一坏情形：供质检快速判断批次要不要回看采集。
     */
    fun hasAnyBadCase(results: List<BlankResult>): Boolean = results.any { it.case != BlankCase.OK }

    /**
     * 修复字段总数：整批被补回默认值的字段累加，供估算数据清洗量。
     */
    fun repairedFieldTotal(results: List<BlankResult>): Int {
        val host = ToeboxblankHost()
        return results.sumOf { host.repairedFieldCount(it) }
    }

    /**
     * 出现过的情形标签清单：按枚举顺序去重，供留痕报告罗列。
     * 为什么去重排序：同一情形重复命中不应在清单里反复出现。
     */
    fun caseLabels(results: List<BlankResult>): List<String> =
        results.map { it.case.label }.distinct().sorted()

    /**
     * 空兜底是否可用：默认中段码三项均在区间内，属本包自检基线。
     * 为什么提供：默认值一旦被改出区间，所有兜底都会连带失效，此处先挡。
     */
    fun defaultsSelfValid(): Boolean {
        val host = ToeboxblankHost()
        val fallback = host.resolveEmpty()
        return repairedValuesValid(listOf(fallback))
    }

    /**
     * 按字段统计修复条数：字段名对被修复次数，供看哪项采集最不稳。
     * 为什么按字段拆：整体修复率看不出是长度缺失多还是宽度误记多。
     */
    fun repairByField(results: List<BlankResult>): Map<String, Int> {
        val host = ToeboxblankHost()
        val tally = mutableMapOf<String, Int>()
        results.forEach { result ->
            val repairs = host.resolveFieldRepairs(result.lengthMm, result.widthMm, result.girthMm)
            repairs.filter { it.repaired }.forEach { repair ->
                tally[repair.field] = (tally[repair.field] ?: 0) + 1
            }
        }
        return tally
    }

    /**
     * 单字段修复条数：指定字段被修复的次数。
     */
    fun repairCountForField(results: List<BlankResult>, field: String): Int =
        repairByField(results)[field] ?: 0

    /**
     * 记录完好率：与 pristineRate 互为印证，一个看整体一个看字段。
     */
    fun validRecordRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val valid = results.count { it.case == BlankCase.OK }
        return valid.toDouble() / results.size
    }

    /**
     * 六类坏情形是否齐全：验收要确认六种兜底都被真实触发过。
     * 为什么单独判定：清单里只命中三类不算六种兜底覆盖完成。
     */
    fun allBadCasesCovered(results: List<BlankResult>): Boolean {
        val covered = results.map { it.case }.toSet()
        val required = setOf(
            BlankCase.EMPTY_LAST,
            BlankCase.ZERO_LENGTH,
            BlankCase.NEG_WIDTH,
            BlankCase.ALL_NAN,
            BlankCase.HUGE,
            BlankCase.TINY
        )
        return required.all { it in covered }
    }

    /**
     * 最严重坏情形：优先全 NaN，其次极巨、极微，依次回退；无坏情形返回 OK。
     * 为什么定优先级：全 NaN 信息量最低，排查时应最先回看。
     */
    fun worstCase(results: List<BlankResult>): BlankCase {
        if (results.any { it.case == BlankCase.ALL_NAN }) return BlankCase.ALL_NAN
        if (results.any { it.case == BlankCase.HUGE }) return BlankCase.HUGE
        if (results.any { it.case == BlankCase.TINY }) return BlankCase.TINY
        if (results.any { it.case == BlankCase.NEG_WIDTH }) return BlankCase.NEG_WIDTH
        if (results.any { it.case == BlankCase.ZERO_LENGTH }) return BlankCase.ZERO_LENGTH
        if (results.any { it.case == BlankCase.EMPTY_LAST }) return BlankCase.EMPTY_LAST
        return BlankCase.OK
    }
}
