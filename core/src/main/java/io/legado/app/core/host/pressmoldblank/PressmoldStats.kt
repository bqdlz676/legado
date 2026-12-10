package io.legado.app.core.host.pressmoldblank

/**
 * PressmoldStats —— 兜底批次统计。
 * 汇总六类情形分布、接住率与归一重量；坏输入与正常输入分桶呈现。
 */
class PressmoldStats {

    /** 批次汇总：总条数、正常条数、兜底条数、接住率、各情形桶、归一干豆合计。 */
    data class BlankSummary(
        val totalCount: Int,
        val okCount: Int,
        val fallbackCount: Int,
        val recoveredRate: Double,
        val buckets: Map<Int, Int>,
        val totalNormalizedDry: Double,
    )

    /**
     * 汇总整批兜底结果。
     * 接住率 = recovered 条数 / 总条数；空批记 0，避免除零。
     */
    fun summarize(results: List<PressmoldFallback>): BlankSummary {
        var ok = 0
        var fallback = 0
        var recovered = 0
        var drySum = 0.0
        val bucket = LinkedHashMap<Int, Int>()

        for (r in results) {
            drySum += r.normalizedDryKg
            bucket[r.caseCode] = (bucket[r.caseCode] ?: 0) + 1
            if (r.recovered) recovered += 1
            if (r.isFallback) fallback += 1 else ok += 1
        }

        val rate = if (results.isEmpty()) 0.0 else recovered.toDouble() / results.size
        return BlankSummary(
            totalCount = results.size,
            okCount = ok,
            fallbackCount = fallback,
            recoveredRate = rate,
            buckets = bucket,
            totalNormalizedDry = drySum,
        )
    }

    /** 某一情形的条数：没有则记 0。 */
    fun countOf(results: List<PressmoldFallback>, caseCode: Int): Int =
        summarize(results).buckets[caseCode] ?: 0

    /** 挑出兜底记录：供排障清单逐条回看是哪类坏输入。 */
    fun fallbackOnly(results: List<PressmoldFallback>): List<PressmoldFallback> =
        results.filter { it.isFallback }

    /** 挑出正常记录：口径干净，可直接进工艺计算。 */
    fun okOnly(results: List<PressmoldFallback>): List<PressmoldFallback> =
        results.filter { !it.isFallback }

    /**
     * 整批是否全部被接住：每条 recovered 都为真才算兜底闭环。
     * 空批不算闭环，避免没录数据被当成兜底成功。
     */
    fun allRecovered(results: List<PressmoldFallback>): Boolean {
        if (results.isEmpty()) return false
        return results.all { it.recovered }
    }

    /** 归一干豆重均值：只在有记录时算；空批记 0，防除零。 */
    fun avgNormalizedDry(results: List<PressmoldFallback>): Double {
        if (results.isEmpty()) return 0.0
        return results.sumOf { it.normalizedDryKg } / results.size
    }

    /**
     * 覆盖度：六条兜底情形各至少出现一次记为覆盖。
     * 用途：验收时确认六条路径都被真实输入走过一遍。
     */
    fun coversAllKnownCases(results: List<PressmoldFallback>): Boolean {
        val host = PressmoldHost()
        val seen = results.map { it.caseCode }.toSet()
        return host.knownCases().all { it in seen }
    }

    /** 未归类条数：编号不在 0 与六类之内的记录，供发现新坏输入模式。 */
    fun unknownCount(results: List<PressmoldFallback>): Int {
        val host = PressmoldHost()
        val known = host.knownCases() + PressmoldCase.OK
        return results.count { it.caseCode !in known }
    }

    /** 严重度分桶：正常 / 截断 / 阻断三类，供排产按类分流。 */
    fun severityBuckets(results: List<PressmoldFallback>, host: PressmoldHost): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (r in results) {
            val code = host.severityOf(r.caseCode)
            bucket[code] = (bucket[code] ?: 0) + 1
        }
        return bucket
    }

    /** 阻断条数：缺料、零倍数、负水分、全 NaN 合计，投产前必须清零。 */
    fun blockedCount(results: List<PressmoldFallback>, host: PressmoldHost): Int =
        results.count { host.isBlocked(it.caseCode) }

    /** 截断托底条数：极巨与极微合计，说明称量端有多少记录被常数收过。 */
    fun clampCount(results: List<PressmoldFallback>): Int =
        results.count { it.caseCode == PressmoldCase.HUGE || it.caseCode == PressmoldCase.TINY }

    /**
     * 归一干豆重分布：归零（缺料/坏数据）、区间内（正常托底后落在上下限之间）、
     * 贴边（等于上限或下限，即被截断托底的记录）。
     */
    fun dryDistribution(results: List<PressmoldFallback>): Map<String, Int> {
        val bucket = LinkedHashMap<String, Int>()
        bucket["zero"] = 0
        bucket["inline"] = 0
        bucket["edge"] = 0
        for (r in results) {
            when {
                r.normalizedDryKg <= 0.0 -> bucket["zero"] = (bucket["zero"] ?: 0) + 1
                r.normalizedDryKg == PressmoldConst.DRY_MAX ||
                    r.normalizedDryKg == PressmoldConst.DRY_MIN ->
                    bucket["edge"] = (bucket["edge"] ?: 0) + 1
                else -> bucket["inline"] = (bucket["inline"] ?: 0) + 1
            }
        }
        return bucket
    }

    /** 阻断记录清单：供排产前逐条补录复测。 */
    fun blockedOnly(
        results: List<PressmoldFallback>,
        host: PressmoldHost,
    ): List<PressmoldFallback> = results.filter { host.isBlocked(it.caseCode) }

    /**
     * 处置动作覆盖：每条记录都能取到非空动作，才算兜底闭环到排产端。
     * 用途：验收时确认六类坏路径都接上了具体处理意见，而不是只记一个错误码。
     */
    fun policyCovered(results: List<PressmoldFallback>, host: PressmoldHost): Boolean =
        results.all { host.actionOf(it.caseCode).isNotBlank() }

    /** 截断记录清单：贴边值的条目，供复核称量是否录错量级。 */
    fun clampOnly(results: List<PressmoldFallback>): List<PressmoldFallback> =
        results.filter { it.caseCode == PressmoldCase.HUGE || it.caseCode == PressmoldCase.TINY }

    /** 阻断率：阻断条数 / 总条数；空批记 0，防除零。投产前该率应降到 0。 */
    fun blockedRate(results: List<PressmoldFallback>, host: PressmoldHost): Double {
        if (results.isEmpty()) return 0.0
        return blockedCount(results, host).toDouble() / results.size
    }

    /** 截断率：托底条数 / 总条数；反映称量端量级录入的偏差程度。 */
    fun clampRate(results: List<PressmoldFallback>): Double {
        if (results.isEmpty()) return 0.0
        return clampCount(results).toDouble() / results.size
    }

    /** 区间内归一干豆重均值：不含归零与贴边记录；无区间内记录记 0。 */
    fun avgInlineDry(results: List<PressmoldFallback>): Double {
        val inline = results.filter {
            it.isInlineDry()
        }
        if (inline.isEmpty()) return 0.0
        return inline.sumOf { it.normalizedDryKg } / inline.size
    }

    /** 归零条数：归一重量为 0 的记录，对应缺料与坏数据路径。 */
    fun zeroDryCount(results: List<PressmoldFallback>): Int =
        results.count { it.normalizedDryKg <= 0.0 }

    /** 各情形处置动作一览：编号到动作文案，供台账整表核对六类路径都有对策。 */
    fun policyTable(host: PressmoldHost): Map<Int, String> =
        (host.knownCases() + PressmoldCase.OK).associateWith { host.actionOf(it) }

    /** 区间内条数：归一重量落在上下限之间、未被截断托底的记录。 */
    fun inlineCount(results: List<PressmoldFallback>): Int =
        results.count { it.isInlineDry() }

    /** 严重度中文名对照：正常 / 截断 / 阻断，供报表表头直接取用。 */
    fun severityLabel(severityCode: Int): String = when (severityCode) {
        PressmoldSeverity.OK -> "正常"
        PressmoldSeverity.CLAMP -> "截断托底"
        PressmoldSeverity.BLOCK -> "阻断待补"
        else -> "未知级别"
    }

    /** 批内是否存在阻断：有阻断记录则排产单不得放行。 */
    fun hasBlocked(results: List<PressmoldFallback>, host: PressmoldHost): Boolean =
        blockedCount(results, host) > 0
}

/** 内部判定扩展：归一重量是否落在区间内（非零、不贴上下限）。 */
private fun PressmoldFallback.isInlineDry(): Boolean {
    if (normalizedDryKg <= 0.0) return false
    if (normalizedDryKg == PressmoldConst.DRY_MAX) return false
    if (normalizedDryKg == PressmoldConst.DRY_MIN) return false
    return true
}
