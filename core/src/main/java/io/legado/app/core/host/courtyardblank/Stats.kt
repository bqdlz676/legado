package io.legado.app.core.host.courtyardblank

/**
 * 兜底派生统计层。
 * 汇总一批兜底结果：正常/兜底计数、钳制比例、案例分布与归一化均值。
 * 空列表回安全默认值，分母为 0 记 0，禁除零。
 */
class CourtyardBlankStats {

    /** 批量兜底汇总指标。 */
    data class BlankStats(
        /** 样本总数。 */
        val total: Int,
        /** 触发兜底的样本数。 */
        val fallbackCount: Int,
        /** 正常样本数。 */
        val normalCount: Int,
        /** 发生过钳制或回退的样本数。 */
        val clampCount: Int,
        /** 各案例分布：案例到样本数。 */
        val distribution: Map<BlankCase, Int>,
        /** 归一化后平均墙长。 */
        val avgLength: Double,
        /** 归一化后平均墙厚。 */
        val avgThickness: Double,
        /** 归一化后平均楼数。 */
        val avgTowers: Double,
    )

    /** 批量派生汇总。 */
    fun derive(results: List<BlankResult>): BlankStats {
        val total = results.size
        val fallbackCount = results.count { it.case != BlankCase.NORMAL }
        val normalCount = results.count { it.case == BlankCase.NORMAL }
        val clampCount = results.count { it.clamped }
        val distribution = results.groupingBy { it.case }.eachCount()
        val avgLength = if (total > 0) results.map { it.length }.average() else 0.0
        val avgThickness = if (total > 0) results.map { it.thickness }.average() else 0.0
        val avgTowers = if (total > 0) results.map { it.towers.toDouble() }.average() else 0.0

        return BlankStats(
            total = total,
            fallbackCount = fallbackCount,
            normalCount = normalCount,
            clampCount = clampCount,
            distribution = distribution,
            avgLength = avgLength,
            avgThickness = avgThickness,
            avgTowers = avgTowers,
        )
    }

    /** 兜底占比：兜底样本 / 总数；总数为 0 记 0。 */
    fun fallbackRatio(stats: BlankStats): Double =
        if (stats.total > 0) stats.fallbackCount.toDouble() / stats.total else 0.0

    /** 案例标签清单：按出现顺序取案例中文名，供报告罗列。 */
    fun caseLabels(results: List<BlankResult>): List<String> =
        results.map { it.case.label }

    /** 单条结果的归一化签名：长度/厚度/楼数拼成一行，便于幂等比对。 */
    fun signature(result: BlankResult): String =
        "${result.case.label}|L=${"%.2f".format(result.length)}" +
            "|T=${"%.2f".format(result.thickness)}|楼=${result.towers}"

    /** 是否全部落在合法区间：归一化值越界即视为兜底未收敛。 */
    fun allInRange(results: List<BlankResult>): Boolean = results.all { r ->
        r.length in BlankSpec.LENGTH_MIN..BlankSpec.LENGTH_MAX &&
            r.thickness in BlankSpec.THICK_MIN..BlankSpec.THICK_MAX &&
            r.towers in BlankSpec.TOWER_MIN..BlankSpec.TOWER_MAX
    }

    /** 案例分布文案：逐条"案例名 × 数量"，供日志直接拼接。 */
    fun distributionText(stats: BlankStats): String =
        stats.distribution.entries.joinToString("，") { (case, count) ->
            "${case.label} × $count"
        }

    /** 单条兜底说明：案例名加原因，供卡片副标题使用。 */
    fun describe(result: BlankResult): String = "${result.case.label}：${result.reason}"

    /** 是否覆盖指定案例：六类兜底验收时逐案勾选。 */
    fun coversCase(results: List<BlankResult>, target: BlankCase): Boolean =
        results.any { it.case == target }

    /** 某案例的全部样本：按案例筛出，供逐案核对归一化值。 */
    fun byCase(results: List<BlankResult>, target: BlankCase): List<BlankResult> =
        results.filter { it.case == target }

    /** 兜底样本是否都被钳制：存在兜底却未标记钳制即视为口径漏标。 */
    fun allFallbackClamped(results: List<BlankResult>): Boolean =
        results.filter { it.case != BlankCase.NORMAL }.all { it.clamped }

    /** 归一化后楼数是否为整数：楼数不允许出现小数残差。 */
    fun towersAreIntegral(results: List<BlankResult>): Boolean =
        results.all { it.towers.toDouble() == Math.floor(it.towers.toDouble()) }

    /** 案例覆盖清单：返回本批出现过的案例标签，去重保序。 */
    fun coveredLabels(results: List<BlankResult>): List<String> =
        results.map { it.case.label }.distinct()
}
