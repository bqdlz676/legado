package io.legado.app.core.host.meshweavestep

import kotlin.math.abs

/** 编目分阶统计宿主：工序分布、边界归属复核、工序链缺口与用工汇总。 */
class MeshWeaveStats {

    /** 汇总载体：工序计数与边界计数分列，非法批次单独落错误码分布。 */
    data class Summary(
        val total: Int,
        val valid: Int,
        val invalid: Int,
        val stageDistribution: Map<MeshWeaveStage, Int>,
        val boundaryHits: Int,
        val missingStages: List<Int>,
        val chainComplete: Boolean,
        val avgLaborMinutes: Double,
        val errorBreakdown: Map<MeshWeaveErr, Int>
    )

    /** 汇总主入口：空批次返回全零汇总，不抛异常、不返回 null。 */
    fun summarize(results: List<MeshWeaveResult>): Summary {
        val valid = results.filter { it.isValid }
        val invalid = results.size - valid.size
        val stages = valid.mapNotNull { it.stage }.groupingBy { it }.eachCount()
        val boundaryCount = valid.count { it.onBoundary }
        val missing = missingStages(results)
        val laborAvg = avg(valid.map { it.laborMinutes })
        val breakdown = results.groupingBy { it.err }.eachCount()
        return Summary(
            results.size,
            valid.size,
            invalid,
            stages,
            boundaryCount,
            missing,
            missing.isEmpty(),
            laborAvg,
            breakdown
        )
    }

    /** 工序计数：按顺序号返回五道工序的条数，缺失工序记零。 */
    fun stageCounts(results: List<MeshWeaveResult>): Map<Int, Int> {
        val counts = MeshWeaveStage.values().associate { it.order to 0 }.toMutableMap()
        results.forEach { r ->
            val order = r.stage?.order
            if (order != null) counts[order] = (counts[order] ?: 0) + 1
        }
        return counts
    }

    /** 边界归属复核：返回压边界的结果列表，逐条核对归低阶口径。 */
    fun boundaryResults(results: List<MeshWeaveResult>): List<MeshWeaveResult> =
        results.filter { it.onBoundary }

    /** 工序链缺口：复用 Host 口径，缺哪道补哪道。 */
    fun missingStages(results: List<MeshWeaveResult>): List<Int> {
        val orders = results.mapNotNull { it.stage?.order }.toSet()
        return MeshWeaveStage.values().filter { !orders.contains(it.order) }.map { it.order }
    }

    /** 各工序平均目数：用于检查工序内目数是否扎堆在边界附近。 */
    fun avgMeshByStage(results: List<MeshWeaveResult>): Map<MeshWeaveStage, Double> {
        return MeshWeaveStage.values().associateWith { stage ->
            val inStage = results.filter { it.stage == stage }
            avg(inStage.map { it.input.meshPerInch })
        }
    }

    /** 有效率：非法批次计入分母，避免有效样本自比虚高。 */
    fun validRate(results: List<MeshWeaveResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.isValid }.toDouble() / results.size
    }

    /** 幂等复核：同一入参连算两次，工序与边界标记必须逐条等值。 */
    fun isIdempotent(host: MeshWeaveHost, inputs: List<MeshWeaveInput>): Boolean {
        val first = host.computeAll(inputs)
        val second = host.computeAll(inputs)
        if (first.size != second.size) return false
        return first.zip(second).all { (x, y) ->
            x.err == y.err &&
                x.stage == y.stage &&
                x.onBoundary == y.onBoundary &&
                abs(x.laborMinutes - y.laborMinutes) <= 1e-6
        }
    }

    /** 边界归属断言辅助：边界目数必须落在其低阶工序内，供测试逐点核对。 */
    fun boundaryOwnershipOk(results: List<MeshWeaveResult>): Boolean {
        return results.filter { it.onBoundary }.all { r ->
            val stage = r.stage ?: return@all false
            r.input.meshPerInch > stage.lowerExclusive &&
                r.input.meshPerInch <= stage.upperInclusive
        }
    }

    /** 各工序用工合计：只累加有效批次，按工序顺序返回。 */
    fun laborByStage(results: List<MeshWeaveResult>): Map<MeshWeaveStage, Double> {
        return MeshWeaveStage.values().associateWith { stage ->
            results.filter { it.stage == stage }.sumOf { it.laborMinutes }
        }
    }

    /** 边界批次占比：压四道边界的批次占有效批次比例，空批次回落零。 */
    fun boundaryRate(results: List<MeshWeaveResult>): Double {
        val valid = results.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.count { it.onBoundary }.toDouble() / valid.size
    }

    /** 工序顺序异常计数：结果列表相邻两条逆序（后一条顺序号更小）记一次。 */
    fun orderViolations(results: List<MeshWeaveResult>): Int {
        val orders = results.map { it.stageOrder }.filter { it > 0 }
        return orders.zipWithNext().count { (a, b) -> b < a }
    }

    /** 工序密度标签分布：粗/中/细/特细各多少批，参照 Host 口径。 */
    fun densityDistribution(results: List<MeshWeaveResult>): Map<String, Int> {
        val host = MeshWeaveHost()
        return results.filter { it.isValid }
            .groupingBy { host.densityLabel(it.input.meshPerInch) }
            .eachCount()
    }

    /** 均值工具：空列表回落零值，杜绝除零。 */
    private fun avg(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }
}
