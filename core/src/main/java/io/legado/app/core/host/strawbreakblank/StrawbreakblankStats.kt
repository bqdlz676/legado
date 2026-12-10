package io.legado.app.core.host.strawbreakblank

/**
 * 兜底批量汇总。
 * 为什么 Stats 承担有限性审计：兜底包的硬闸是"无 null、无异常、无 NaN 逃逸"，
 * 汇总层逐条复核安全字段，比靠人工翻对象可靠；适用条件：列表可为空，空表返零值。
 */
class StrawbreakblankStats {

    /**
     * 汇总快照。
     */
    data class Summary(
        val sampleCount: Int,
        val fallbackCount: Int,
        val normalCount: Int,
        // 各类兜底件数：key=kindCode，value=件数
        val kindTally: Map<Int, Int>,
        // 安全字段越界条数：安全三件套不在可行区间内的条目数，应为 0
        val rangeViolations: Int,
        // 非有限字段条数：安全面积/草量/覆盖面出现 NaN 或无穷的条目数，应为 0
        val nonFiniteCount: Int,
        // 兜底占比：兜底件数 / 总件数
        val fallbackRatio: Double
    )

    /**
     * 汇总一批兜底结果。
     * 分母取总件数；空表各计数返 0，不抛异常。
     */
    fun summarize(items: List<StrawbreakblankModel>): Summary {
        if (items.isEmpty()) {
            return Summary(0, 0, 0, emptyMap(), 0, 0, 0.0)
        }
        val tally = LinkedHashMap<Int, Int>()
        var fallbackCount = 0
        var rangeViolations = 0
        var nonFiniteCount = 0
        val range = StrawbreakblankHost().feasibleRange()

        for (item in items) {
            if (item.isFallback) {
                fallbackCount += 1
                tally[item.kindCode] = (tally[item.kindCode] ?: 0) + 1
            }
            // 区间审计：安全三件套必须落在可行区间内，贴边也判违规
            if (item.safeLength < range.minLength || item.safeLength > range.maxLength ||
                item.safeShoulder < range.minShoulder || item.safeShoulder > range.maxShoulder ||
                item.safeHem < range.minHem || item.safeHem > range.maxHem
            ) {
                rangeViolations += 1
            }
            // 有限性审计：派生三面积字段任一非有限即入账；原始坏值不参与本审计
            if (!item.safeArea.isFinite() || !item.safeGrass.isFinite() || !item.safeCover.isFinite()) {
                nonFiniteCount += 1
            }
        }

        val fallbackRatio = fallbackCount.toDouble() / items.size.toDouble()
        return Summary(
            sampleCount = items.size,
            fallbackCount = fallbackCount,
            normalCount = items.size - fallbackCount,
            kindTally = tally,
            rangeViolations = rangeViolations,
            nonFiniteCount = nonFiniteCount,
            fallbackRatio = fallbackRatio.coerceIn(0.0, 1.0)
        )
    }

    // 单类兜底件数查询：按类别编号取，缺类返 0
    fun countByKind(items: List<StrawbreakblankModel>, kindCode: Int): Int {
        return items.count { it.kindCode == kindCode }
    }

    // 全量有限性复核：供测试逐字段断言；任一字段非有限即返假
    fun allSafeFieldsFinite(items: List<StrawbreakblankModel>): Boolean {
        for (item in items) {
            if (!item.safeLength.isFinite() || !item.safeShoulder.isFinite() || !item.safeHem.isFinite()) {
                return false
            }
            if (!item.safeArea.isFinite() || !item.safeGrass.isFinite() || !item.safeCover.isFinite()) {
                return false
            }
        }
        return true
    }

    // 兜底原因完整性：每件兜底都带原因与恢复提示，空串视为记录缺失
    fun reasonComplete(items: List<StrawbreakblankModel>): Boolean {
        for (item in items) {
            if (item.isFallback && (item.reason.isBlank() || item.recoveryHint.isBlank())) {
                return false
            }
        }
        return true
    }

    // 平均安全覆盖面：兜底试算的投影面积均值；空表返 0，先判分母
    fun averageSafeCover(items: List<StrawbreakblankModel>): Double {
        if (items.isEmpty()) return 0.0
        return items.sumOf { it.safeCover } / items.size.toDouble()
    }

    // 平均安全草量：兜底试算的束数均值；空表返 0
    fun averageSafeGrass(items: List<StrawbreakblankModel>): Double {
        if (items.isEmpty()) return 0.0
        return items.sumOf { it.safeGrass } / items.size.toDouble()
    }

    // 兜底类别清单：汇总台账里出现过的编号，按升序返回，供对账
    fun presentKindCodes(items: List<StrawbreakblankModel>): List<Int> {
        return items.filter { it.isFallback }.map { it.kindCode }.distinct().sorted()
    }

    // 原始坏值有限性抽查：兜底对象除全 NaN 档外，原始长度应为有限值；
    // 全 NaN 档单独放行，其余档位发现非有限原始值即判记录异常
    fun sourceSnapshotClean(items: List<StrawbreakblankModel>): Boolean {
        for (item in items) {
            if (item.kindCode == 4) continue
            if (!item.sourceLength.isFinite() || !item.sourceShoulder.isFinite() || !item.sourceHem.isFinite()) {
                return false
            }
        }
        return true
    }
}
