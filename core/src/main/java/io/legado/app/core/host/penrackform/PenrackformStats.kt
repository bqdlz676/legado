package io.legado.app.core.host.penrackform

/**
 * 笔架山·形制汇总：把多条推算结果聚合成统计报告。
 * 适用条件：只做计数与均值汇总，不回改单条结果；汇总口径可由报告字段逐项回源。
 */

/** 形制汇总报告：总量、成败、槽数/笔位/面积合计与均值、极值、失败码分布。 */
data class PenrackformStatsReport(
    val total: Int,
    val success: Int,
    val fail: Int,
    val sumGrooves: Int,
    val sumCapacity: Int,
    val sumBaseArea: Double,
    val avgBaseArea: Double,
    val avgCapacity: Double,
    val maxGrooves: Int,
    val maxCapacity: Int,
    val minArea: Double,
    val maxArea: Double,
    val failByCode: Map<Int, Int>,
)

/** 汇总器：内部持有已记录结果，record 追加，summarize 出报告，reset 清空重来。 */
class PenrackformStats {

    // 已记录结果列表：只追加不修改，保证汇总可复算。
    private val results = mutableListOf<PenrackformResult>()

    /** 追加一条推算结果。 */
    fun record(result: PenrackformResult) {
        results.add(result)
    }

    /** 批量追加：逐条 record，口径与单条一致。 */
    fun recordAll(items: List<PenrackformResult>) {
        results.addAll(items)
    }

    /** 清空记录：供新一轮来料汇总前复位，避免上一批数据混入。 */
    fun reset() {
        results.clear()
    }

    /** 当前已记录条数。 */
    fun size(): Int {
        return results.size
    }

    /** 成功条目子集：失败条目数值为零，汇总极值时先过滤口径更清。 */
    private fun successItems(): List<PenrackformResult> {
        return results.filter { it.code == PenrackformCode.OK }
    }

    /**
     * 生成汇总报告。
     * 均值与极值防除零：成功条数为 0 时面积、均值回退 0.0，极值按空集兜底。
     */
    fun summarize(): PenrackformStatsReport {
        // 总量即记录条数。
        val total = results.size
        // 成功条目：状态码为 OK。
        val success = successItems().size
        // 失败条目：总量减成功量，避免再遍历一次计数。
        val fail = total - success
        // 凹槽数合计：只累加成功条目。
        val sumGrooves = successItems().sumOf { it.grooves }
        // 可架笔数合计：同上，只计成功条目。
        val sumCapacity = successItems().sumOf { it.capacity }
        // 底面积合计：累加成功条目面积。
        val sumArea = successItems().sumOf { it.baseArea }
        // 面积均值防除零：成功数为 0 时回退 0.0。
        val avgArea = if (success > 0) sumArea / success else 0.0
        // 笔位均值防除零：成功数为 0 时回退 0.0。
        val avgCapacity = if (success > 0) sumCapacity.toDouble() / success else 0.0
        // 凹槽极值：无成功条目时回退 0。
        val maxGrooves = successItems().maxOfOrNull { it.grooves } ?: 0
        // 笔位极值：同上。
        val maxCapacity = successItems().maxOfOrNull { it.capacity } ?: 0
        // 面积极小值：空集回退 0.0。
        val minArea = successItems().minOfOrNull { it.baseArea } ?: 0.0
        // 面积极大值：空集回退 0.0。
        val maxArea = successItems().maxOfOrNull { it.baseArea } ?: 0.0
        // 失败码分布：按状态码分组计数，便于看哪类越界最多。
        val failByCode = results
            .filter { it.code != PenrackformCode.OK }
            .groupingBy { it.code }
            .eachCount()
        return PenrackformStatsReport(
            total = total,
            success = success,
            fail = fail,
            sumGrooves = sumGrooves,
            sumCapacity = sumCapacity,
            sumBaseArea = sumArea,
            avgBaseArea = avgArea,
            avgCapacity = avgCapacity,
            maxGrooves = maxGrooves,
            maxCapacity = maxCapacity,
            minArea = minArea,
            maxArea = maxArea,
            failByCode = failByCode,
        )
    }

    /**
     * 成功率：成功条数 / 总条数，总量为 0 时回退 0.0。
     * 适用条件：供上层看板直接取用，避免各处重复写除零判断。
     */
    fun successRate(): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val success = results.count { it.code == PenrackformCode.OK }
        return success.toDouble() / results.size
    }

    /** 失败条数：总量减成功量，供看板单独展示淘汰率。 */
    fun failCount(): Int {
        return results.size - results.count { it.code == PenrackformCode.OK }
    }

    /** 指定失败码的条数：无该码时回退 0，便于看单一越界维度占比。 */
    fun failCountOf(code: Int): Int {
        return results.count { it.code == code }
    }
}
