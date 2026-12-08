package io.legado.app.core.host.fanleafblank

/**
 * 兜底台账汇总：统计六类命中条数、健康占比、补录队列与分类清单。
 * 适用条件：只汇总本宿主产出的兜底结果；空台账回零值，不抛异常。
 */
class FanleafblankStats {

    /** 汇总报告：六类逐一落位，未命中的类别记 0。 */
    data class Report(
        val total: Int,
        val matchedCount: Int,
        val healthyCount: Int,
        val matchedRatio: Double,
        val healthyRatio: Double,
        val tally: Map<Int, Int>,
    )

    /** 汇总兜底结果：健康条目与命中条目分开计数。 */
    fun summarize(results: List<FanleafblankResult>): Report {
        val tally = HashMap<Int, Int>()
        for (case in BlankCase.values()) tally[case.code] = 0
        for (r in results) {
            tally[r.reasonCode] = (tally[r.reasonCode] ?: 0) + 1
        }
        val matched = results.count { it.matched }
        val healthy = results.size - matched
        return Report(
            total = results.size,
            matchedCount = matched,
            healthyCount = healthy,
            matchedRatio = ratio(matched, results.size),
            healthyRatio = ratio(healthy, results.size),
            tally = tally,
        )
    }

    /** 占比：分母为零回零，禁止除零。 */
    private fun ratio(part: Int, whole: Int): Double {
        if (whole <= 0) return 0.0
        return part.toDouble() / whole.toDouble()
    }

    /** 指定原因码的条数：补录按类分派时用。 */
    fun countByCode(results: List<FanleafblankResult>, code: Int): Int {
        return results.count { it.reasonCode == code }
    }

    /** 指定原因码的清单：逐类拉取待补录条目。 */
    fun listByCode(results: List<FanleafblankResult>, code: Int): List<FanleafblankResult> {
        return results.filter { it.reasonCode == code }
    }

    /** 命中兜底的清单：所有异常输入一篮子登记。 */
    fun matchedList(results: List<FanleafblankResult>): List<FanleafblankResult> {
        return results.filter { it.matched }
    }

    /** 健康条目清单：未触发兜底的正常输入。 */
    fun healthyList(results: List<FanleafblankResult>): List<FanleafblankResult> {
        return results.filter { !it.matched }
    }

    /** 命中最多的类别码：排补录优先级时看哪一类最多；空台账回 0。 */
    fun dominantCase(results: List<FanleafblankResult>): Int {
        val report = summarize(results)
        return report.tally.filterKeys { it != BLANK_OK }
            .maxByOrNull { it.value }?.key ?: BLANK_OK
    }

    /** 各类别中文标签对照：展示层直读，不另拼文案。 */
    fun labels(): Map<Int, String> {
        return BlankCase.values().associate { it.code to it.label }
    }

    /**
     * 补录队列：把命中条目按类别聚成 RepairNote，再按优先级升序排。
     * 同一优先级按原因码升序，保证同一批次两次排出的顺序一致。
     */
    fun repairQueue(results: List<FanleafblankResult>): List<BlankRepairNote> {
        val matched = matchedList(results)
        if (matched.isEmpty()) return emptyList()
        val grouped = HashMap<Int, MutableList<FanleafblankResult>>()
        for (r in matched) {
            val list = grouped.getOrPut(r.reasonCode) { ArrayList() }
            list.add(r)
        }
        val notes = grouped.map { (code, list) ->
            val blank = BlankCase.of(code)
            BlankRepairNote(
                code = code,
                key = blank.key,
                label = blank.label,
                suggestion = blank.suggestion,
                priority = blank.priority,
                count = list.size,
            )
        }
        return notes.sortedWith(
            compareBy<BlankRepairNote> { it.sortKey.first }.thenBy { it.sortKey.second }
        )
    }

    /** 队列首位：最优先补录的一类；空队列回 null。 */
    fun firstInQueue(results: List<FanleafblankResult>): BlankRepairNote? {
        return repairQueue(results).firstOrNull()
    }

    /** 待补录总数：队列各类条数之和，与 matchedCount 对齐。 */
    fun pendingCount(results: List<FanleafblankResult>): Int {
        return matchedList(results).size
    }

    /** 类别键名集合：落账去重时取用，不含 NONE。 */
    fun matchedKeys(results: List<FanleafblankResult>): Set<String> {
        return matchedList(results).map { it.caseKey }.toSet()
    }

    /** 按优先级阈值筛队列：只看优先级不高于给定值的类别。 */
    fun queueWithinPriority(
        results: List<FanleafblankResult>,
        maxPriority: Int,
    ): List<BlankRepairNote> {
        return repairQueue(results).filter { it.priority <= maxPriority }
    }

    /** 命中条目的中文标签清单：去重后展示，便于一眼看出异常类型。 */
    fun matchedLabels(results: List<FanleafblankResult>): List<String> {
        return matchedList(results).map { it.reasonLabel }.distinct()
    }

    /** 按优先级分组的待补录条数：高优先级先排，组内按码升序。 */
    fun pendingByPriority(results: List<FanleafblankResult>): Map<Int, Int> {
        val grouped = HashMap<Int, Int>()
        for (note in repairQueue(results)) {
            grouped[note.priority] = (grouped[note.priority] ?: 0) + note.count
        }
        return grouped.toSortedMap()
    }
}
