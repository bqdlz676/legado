package io.legado.app.core.a2.ruleidx2

/**
 * 规则索引内核：按条件字段建倒排，命中按字段与取值精确等值过滤，
 * 仲裁按优先级降序、入表次序升序稳定破平，同优先级同次序留推定平局。
 *
 * 纯计算：无 IO、无线程、无可变全局；倒排表构造后只读，回执为不可变 data class。
 * 本层只做命中筛选与次序仲裁；规则编译、取值归一化以外的语义归上层。
 */
class RuleIndex2(entries: List<RuleEntry2>) {

    /** 入库预备条目：优先级已夹回，字段 / 取值已归一。 */
    private data class Prepared(
        val id: Int,
        val field: String,
        val value: String,
        val priority: Int,
        val order: Int,
        val clamped: Boolean,
    )

    private val total: Int = entries.size
    private val legal: Int
    private val prepared: List<Prepared>
    private val postings: Map<String, Map<String, List<Prepared>>>

    init {
        val list = ArrayList<Prepared>()
        entries.forEachIndexed { index, e ->
            val illegal = e.id < 0 ||
                !RuleField2.isValidField(e.field) ||
                !RuleField2.isValidValue(e.value)
            if (illegal) return@forEachIndexed
            val (priority, clamped) = RuleField2.clampPriority(e.priority)
            val order = if (e.order < 0) index else e.order
            list.add(
                Prepared(
                    id = e.id,
                    field = RuleField2.normalize(e.field),
                    value = RuleField2.normalize(e.value),
                    priority = priority,
                    order = order,
                    clamped = clamped,
                ),
            )
        }
        val byField = LinkedHashMap<String, MutableMap<String, MutableList<Prepared>>>()
        for (p in list) {
            val byValue = byField.getOrPut(p.field) { LinkedHashMap() }
            byValue.getOrPut(p.value) { ArrayList() }.add(p)
        }
        postings = byField.mapValues { field ->
            field.value.mapValues { bucket -> bucket.value.toList() }
        }
        legal = list.size
        prepared = list.distinctBy { it.id }
    }

    /**
     * 条件命中：每个条件字段都须等值匹配，跨字段取交集；条件表为空判 INVALID。
     * 仲裁排序：优先级降序 → 次序升序 → 编号升序；胜者为最高优先级组。
     */
    fun query(conditions: Map<String, String>): RuleVerdict2 {
        if (conditions.isEmpty()) {
            return RuleVerdict2(emptyList(), emptyList(), 0, RuleMark2.INVALID)
        }
        var candidateIds: Set<Int>? = null
        for ((rawField, rawValue) in conditions) {
            val field = RuleField2.normalize(rawField)
            val value = RuleField2.normalize(rawValue)
            val hits = postings[field]?.get(value).orEmpty()
            val ids = hits.map { it.id }.toSet()
            candidateIds = if (candidateIds == null) ids else candidateIds intersect ids
            if (candidateIds!!.isEmpty()) break
        }
        val ids = candidateIds.orEmpty()
        val matches = prepared
            .filter { it.id in ids }
            .distinctBy { it.id }
            .map {
                RuleMatch2(
                    id = it.id,
                    priority = it.priority,
                    order = it.order,
                    mark = if (it.clamped) RuleMark2.CLAMPED else RuleMark2.PLAIN,
                )
            }
        val ranked = matches.sortedWith(
            compareBy({ -it.priority }, { it.order }, { it.id }),
        )
        if (ranked.isEmpty()) {
            return RuleVerdict2(emptyList(), emptyList(), 0, RuleMark2.PLAIN)
        }
        val topPriority = ranked.first().priority
        val winnerRows = ranked.filter { it.priority == topPriority }
        val winners = winnerRows.map { it.id }

        // 胜者组内按次序分组：同优先级同次序的 ≥2 人为不可破平平局组。
        var tieGroups = 0
        var i = 0
        while (i < winnerRows.size) {
            var j = i
            val orderI = winnerRows[i].order
            while (j < winnerRows.size && winnerRows[j].order == orderI) j++
            if (j - i >= 2) tieGroups++
            i = j
        }
        val unresolvedTie = winnerRows.size >= 2 &&
            winnerRows.distinctBy { it.order }.size == 1

        val mark = when {
            ranked.any { it.mark == RuleMark2.CLAMPED } -> RuleMark2.CLAMPED
            unresolvedTie -> RuleMark2.ASSUMED
            else -> RuleMark2.PLAIN
        }
        return RuleVerdict2(ranked, winners, tieGroups, mark)
    }

    /** 建表对账回执：总数、入表数、剔除数、优先级钳制数。 */
    fun buildSummary(): RuleBuild2 {
        val invalid = total - legal
        val clamped = prepared.count { it.clamped }
        return RuleBuild2(total = total, valid = prepared.size, invalid = invalid, clamped = clamped)
    }
}
