package io.legado.app.core.host.mineshaftform

/**
 * 形制聚合结果：把一批矿硐估算结果汇总成史志注记可用的总账。
 * 为什么只累加有效条目：无效条目数值为零，累加进总账会虚增样本数但不贡献体量。
 */
data class FormStats(
    val count: Int, // 传入条目总数，含无效条目
    val okCount: Int, // 有效条目数，均值与合计都基于这一部分
    val errorCount: Int, // 无效条目数，反映注记来源的残缺比例
    val totalArea: Double, // 有效断面面积合计，平方米
    val totalVentilation: Double, // 有效通风量合计，立方米每秒
    val totalVolume: Double, // 有效可采体积合计，立方米
    val averageArea: Double, // 条均断面面积，平方米；无有效条目时为 0.0
    val averageVolume: Double, // 条均可采体积，立方米；无有效条目时为 0.0
    val averageVentilation: Double, // 条均通风量，立方米每秒；无有效条目时为 0.0
    val errorRate: Double, // 无效条目占比，0 到 1；无条目时为 0.0
    val maxArea: Double, // 单条最大断面面积，平方米
    val maxVolume: Double // 单条最大可采体积，立方米
)

/**
 * 形制聚合宿主：逐条累加 FormResult，输出确定的统计对象。
 * 空清单口径：返回全零统计，不抛异常，调用方据此判断"无段可注记"。
 */
class MineshaftformStats {

    /**
     * 汇总入口：遍历结果清单，有效条目累加三项体量，无效条目只计错误数。
     * 为什么不原地修改入参：清单可能被注记页复用，聚合保持只读。
     */
    fun summarize(results: List<FormResult>): FormStats {
        var count = 0
        var okCount = 0
        var errorCount = 0
        var totalArea = 0.0
        var totalVentilation = 0.0
        var totalVolume = 0.0
        var maxArea = 0.0
        var maxVolume = 0.0

        for (result in results) {
            count += 1
            if (result.isOk) {
                // 有效条目：三项体量分别累加，面积与体积不互相替代
                okCount += 1
                totalArea += result.area
                totalVentilation += result.ventilation
                totalVolume += result.oreVolume
                // 极值逐段比较：首条有效结果直接赋值，之后取较大值
                maxArea = maxOf(maxArea, result.area)
                maxVolume = maxOf(maxVolume, result.oreVolume)
            } else {
                // 无效条目：只计次，数值不累加，避免零值拉低条均体量
                errorCount += 1
            }
        }

        // 条均口径：以有效条目数为分母；分母为零时返回 0.0，禁止除零
        val averageArea = if (okCount > 0) totalArea / okCount else 0.0
        val averageVolume = if (okCount > 0) totalVolume / okCount else 0.0
        val averageVentilation = if (okCount > 0) totalVentilation / okCount else 0.0
        // 错误率以总条目为分母；无条目时为零，避免除零
        val errorRate = if (count > 0) errorCount.toDouble() / count else 0.0

        return FormStats(
            count = count,
            okCount = okCount,
            errorCount = errorCount,
            totalArea = totalArea,
            totalVentilation = totalVentilation,
            totalVolume = totalVolume,
            averageArea = averageArea,
            averageVolume = averageVolume,
            averageVentilation = averageVentilation,
            errorRate = errorRate,
            maxArea = maxArea,
            maxVolume = maxVolume
        )
    }

    /**
     * 单条便捷汇总：注记页只落一段时直接取统计对象，免去包一层清单。
     */
    fun summarizeOne(result: FormResult): FormStats {
        return summarize(listOf(result))
    }

    /**
     * 空清单兜底：与 summarize(emptyList()) 等价，语义上显式表达"无段"。
     */
    fun empty(): FormStats {
        return summarize(emptyList())
    }

    /**
     * 有效体量是否成规模：有效条目不少于两条且总体积为正，供注记页判断是否值得展开对照。
     */
    fun hasSubstantialVolume(stats: FormStats): Boolean {
        return stats.okCount >= 2 && stats.totalVolume > 0.0
    }

    /**
     * 残缺程度评级：按错误率分三档，返回注记页可直接展示的档名。
     * 阈值口径：0 为完整；低于半残为轻度；其余为重度。
     */
    fun damageLevel(stats: FormStats): String {
        return when {
            stats.errorRate <= 0.0 -> "完整"
            stats.errorRate < 0.5 -> "轻度残缺"
            else -> "重度残缺"
        }
    }

    /**
     * 体积断面比：总体积除总面积，反映单位断面对应的平均掘进深度口径。
     * 总面积为零时返回零，禁止除零。
     */
    fun volumePerArea(stats: FormStats): Double {
        return if (stats.totalArea > 0.0) stats.totalVolume / stats.totalArea else 0.0
    }

    /**
     * 总账一行摘要：条目数、有效数、总体积与残缺档，供注记列表直接落一行说明。
     */
    fun summaryLine(stats: FormStats): String {
        return "共 ${stats.count} 条，有效 ${stats.okCount} 条，总体积 %.2f 立方米，${damageLevel(stats)}".format(stats.totalVolume)
    }
}
