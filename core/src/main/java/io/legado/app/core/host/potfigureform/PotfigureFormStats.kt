package io.legado.app.core.host.potfigureform

/**
 * 俑体形制批量统计：对一批快照汇总用料、模数分布与备料充足率。
 * 为什么单独成 Stats 层：单条推算在 Host，跨条汇总属于读数视角，
 * 拆开后 Host 不必为批量场景增加状态，统计口径也可单独复核。
 * 适用条件：输入列表可为空，空列表返回零值汇总，不抛异常。
 */
class PotfigureFormStats {

    /** 汇总结果对象：全部字段为确定数值，空批时回落为 0。 */
    data class FormSummary(
        val total: Int,
        val valid: Int,
        val invalid: Int,
        val avgConsumptionKg: Double,
        val totalConsumptionKg: Double,
        val tallestCm: Double,
        val modulusDistribution: Map<Int, Int>,
        val sufficiencyRate: Double
    )

    /** 汇总入口：遍历快照，只统计错误码为 OK 的记录参与用料与充足率。 */
    fun summarize(snapshots: List<PotfigureFormSnapshot>): FormSummary {
        // 空批直接给零值结构，避免后续除零；这是兜底分支而不是降级功能。
        if (snapshots.isEmpty()) {
            return FormSummary(0, 0, 0, 0.0, 0.0, 0.0, emptyMap(), 0.0)
        }
        val validList = snapshots.filter { it.result.errorCode == PotfigureCode.OK }
        val invalid = snapshots.size - validList.size

        // 总耗泥量逐项累加；合法记录之外不参与，防止脏值拉偏均值。
        var totalConsumption = 0.0
        var tallest = 0.0
        val modulusBuckets = HashMap<Int, Int>()
        var sufficientCount = 0
        for (snap in validList) {
            totalConsumption += snap.result.clayConsumptionKg
            if (snap.input.heightCm > tallest) {
                tallest = snap.input.heightCm
            }
            val key = snap.result.segmentModulus
            modulusBuckets[key] = (modulusBuckets[key] ?: 0) + 1
            if (snap.result.sufficient) {
                sufficientCount += 1
            }
        }

        // 均值与充足率：分母先判零，合法记录为零时回落 0，杜绝除零异常。
        val avgConsumption = if (validList.isEmpty()) 0.0 else totalConsumption / validList.size
        val sufficiencyRate = if (validList.isEmpty()) 0.0 else sufficientCount.toDouble() / validList.size
        return FormSummary(
            total = snapshots.size,
            valid = validList.size,
            invalid = invalid,
            avgConsumptionKg = avgConsumption,
            totalConsumptionKg = totalConsumption,
            tallestCm = tallest,
            modulusDistribution = modulusBuckets,
            sufficiencyRate = sufficiencyRate
        )
    }

    /** 单批用料清单：返回每条合法记录的耗泥量排序，便于备料排产。 */
    fun consumptionRanking(snapshots: List<PotfigureFormSnapshot>): List<Pair<String, Double>> {
        // 过滤非法记录后按耗泥量降序；名称用俑高+肩宽拼出，避免引入外部编号体系。
        return snapshots
            .filter { it.result.errorCode == PotfigureCode.OK }
            .map { snap ->
                val label = "h${formatCm(snap.input.heightCm)}·s${formatCm(snap.input.shoulderCm)}"
                label to snap.result.clayConsumptionKg
            }
            .sortedByDescending { it.second }
    }

    /** 模数分布占比：返回每个模数段占合法记录的比例，供工艺备注使用。 */
    fun modulusRatio(snapshots: List<PotfigureFormSnapshot>): Map<Int, Double> {
        val summary = summarize(snapshots)
        if (summary.valid == 0) {
            return emptyMap()
        }
        val ratioMap = HashMap<Int, Double>()
        for ((modulus, count) in summary.modulusDistribution) {
            ratioMap[modulus] = count.toDouble() / summary.valid
        }
        return ratioMap
    }

    /** 缺料件数：合法记录中备料不足的条数，供补泥排产使用。 */
    fun deficitCount(snapshots: List<PotfigureFormSnapshot>): Int {
        return snapshots.count { it.result.errorCode == PotfigureCode.OK && !it.result.sufficient }
    }

    /** 缺料缺口合计：所有不足件的缺口泥料量求和，分母为零自然回落 0。 */
    fun totalGapKg(snapshots: List<PotfigureFormSnapshot>): Double {
        var gap = 0.0
        for (snap in snapshots) {
            if (snap.result.errorCode == PotfigureCode.OK) {
                gap += snap.result.clayGapKg
            }
        }
        return gap
    }

    /** 单件最低耗泥：合法记录中耗泥量最小值；空批回落 0。 */
    fun minConsumption(snapshots: List<PotfigureFormSnapshot>): Double {
        val valid = snapshots.filter { it.result.errorCode == PotfigureCode.OK }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.minOf { it.result.clayConsumptionKg }
    }

    /** 充足件清单：返回备料充足记录的标签与耗泥量，供备料核对。 */
    fun sufficientList(snapshots: List<PotfigureFormSnapshot>): List<Pair<String, Double>> {
        return snapshots
            .filter { it.result.errorCode == PotfigureCode.OK && it.result.sufficient }
            .map { snap ->
                val label = "h${formatCm(snap.input.heightCm)}·s${formatCm(snap.input.shoulderCm)}"
                label to snap.result.clayConsumptionKg
            }
    }

    /** 各模数段平均耗泥：段序号到均值的映射，空段不出现。 */
    fun avgConsumptionByModulus(snapshots: List<PotfigureFormSnapshot>): Map<Int, Double> {
        val sums = HashMap<Int, Double>()
        val counts = HashMap<Int, Int>()
        for (snap in snapshots) {
            if (snap.result.errorCode != PotfigureCode.OK) {
                continue
            }
            val key = snap.result.segmentModulus
            sums[key] = (sums[key] ?: 0.0) + snap.result.clayConsumptionKg
            counts[key] = (counts[key] ?: 0) + 1
        }
        val averages = HashMap<Int, Double>()
        for ((key, sum) in sums) {
            averages[key] = sum / (counts[key] ?: 1)
        }
        return averages
    }

    /** 厘米数值文案化：保留一位小数，仅用于标签展示。 */
    private fun formatCm(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        return String.format("%.1f", safe)
    }
}
