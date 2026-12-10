package io.legado.app.core.host.framejointblank

/**
 * 兜底统计主机：汇总一批兜底注记的情形分布与安全值完整性。
 * 统计只读注记；空批次给零值快照，禁止抛异常。
 */
class FramejointBlankStats {

    /** 兜底汇总快照。 */
    data class Snapshot(
        val total: Int,
        val fallbackCount: Int,
        val normalCount: Int,
        val allSafeFinite: Boolean,
        val caseCounts: Map<BlankCase, Int>
    )

    /**
     * 汇总一批兜底注记。
     * 安全值完整性逐条核对：任一 safe 字段非有限则整体标记不通过。
     */
    fun summarize(rows: List<FramejointBlankModel>): Snapshot {
        // 空批次零值快照，调用方无需判空。
        if (rows.isEmpty()) {
            return Snapshot(0, 0, 0, true, emptyMap())
        }
        // 兜底条目与正常条目分开计数，便于评估上游输入质量。
        val fallback = rows.count { it.errorCode != FramejointBlankSpec.CODE_OK }
        val normal = rows.size - fallback
        // 逐情形计数：六种兜底加正常态，全部纳入分布表。
        val counts = rows.groupingBy { it.caseTag }.eachCount()
        // 安全值有限性：任一条目不满足则整体不通过。
        val allFinite = rows.all {
            it.safeLength.isFinite() && it.safeHeight.isFinite() && it.safeCount >= 0
        }
        return Snapshot(
            total = rows.size,
            fallbackCount = fallback,
            normalCount = normal,
            allSafeFinite = allFinite,
            caseCounts = counts
        )
    }

    /** 取指定情形的条目数；未出现返回 0。 */
    fun countByCase(rows: List<FramejointBlankModel>, tag: BlankCase): Int {
        return rows.count { it.caseTag == tag }
    }

    /** 兜底占比：兜底条目数占全部条目比例；空批次返回 0。 */
    fun fallbackRatio(rows: List<FramejointBlankModel>): Double {
        if (rows.isEmpty()) return 0.0
        return countFallback(rows).toDouble() / rows.size
    }

    /** 兜底条目总数。 */
    fun countFallback(rows: List<FramejointBlankModel>): Int {
        return rows.count { it.errorCode != FramejointBlankSpec.CODE_OK }
    }

    /** 各兜底情形计数：六种兜底加正常态，分布表与快照口径一致。 */
    fun fallbackByCase(rows: List<FramejointBlankModel>): Map<BlankCase, Int> {
        return rows.groupingBy { it.caseTag }.eachCount()
    }

    /** 兜底条目清单：触发过兜底的记录单独拉出，供回溯输入质量。 */
    fun fallbackList(rows: List<FramejointBlankModel>): List<FramejointBlankModel> {
        return rows.filter { it.errorCode != FramejointBlankSpec.CODE_OK }
    }

    /** 正常条目清单：未触发兜底的记录，供合格批次汇总。 */
    fun normalList(rows: List<FramejointBlankModel>): List<FramejointBlankModel> {
        return rows.filter { it.errorCode == FramejointBlankSpec.CODE_OK }
    }

    /** 最大钳制幅度：改动最剧烈的一条，用于评估兜底风险上限。 */
    fun maxDeviation(rows: List<FramejointBlankModel>): Double {
        if (rows.isEmpty()) return 0.0
        val host = FramejointBlankHost()
        return rows.maxOf { host.deviation(it) }
    }

    /** 平均钳制幅度：兜底条目安全长相对原始长的平均改动量，越大说明输入越偏。 */
    fun avgDeviation(rows: List<FramejointBlankModel>): Double {
        if (rows.isEmpty()) return 0.0
        val host = FramejointBlankHost()
        return rows.map { host.deviation(it) }.average()
    }

    /** 正常条目占比：未触发兜底的比例；空批次返回零。 */
    fun normalRatio(rows: List<FramejointBlankModel>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.count { it.errorCode == FramejointBlankSpec.CODE_OK }.toDouble() / rows.size
    }

    /**
     * 确定性核对：同一批输入两次兜底结果逐条等值，说明兜底口径可复现。
     */
    fun deterministic(a: List<FramejointBlankModel>, b: List<FramejointBlankModel>): Boolean {
        if (a.size != b.size) return false
        return a.zip(b).all { pair -> pair.first == pair.second }
    }
}
