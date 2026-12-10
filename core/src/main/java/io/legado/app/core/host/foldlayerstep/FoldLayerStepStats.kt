package io.legado.app.core.host.foldlayerstep

/**
 * 分阶汇总统计：对一批分阶结果做阶段计数、主阶判定与非法分组。
 * 纯函数聚合，不持有可变状态；空批次返全零汇总，不做除零。
 */

/** 汇总出参：批次总量、成功/失败计数、各阶段条数、出现最多的阶段。 */
data class StepSummary(
    // 样本总数：含成功落阶与失败兜底两类。
    val total: Int,
    // 成功落阶的样本数。
    val okCount: Int,
    // 失败兜底的样本数。
    val invalidCount: Int,
    // 阶段中文名到条数的映射；失败样本不进阶段表。
    val stageCounts: Map<String, Int>,
    // 出现条数最多的阶段中文名；空批次为空串。
    val dominantStage: String,
    // 失败样本按错误码分组计数。
    val invalidByCode: Map<Int, Int>
)

/** 分阶汇总宿主：重复汇总同一批次结果一致，无随机与缓存。 */
class FoldLayerStepStats {

    /** 安全比值：分母非正返 0，避免空批次除零；用于合格率、阶段占比类统计。 */
    fun safeRatio(part: Int, whole: Int): Double {
        // whole 为 0 时没有可比基准，直接归零而不抛算术异常。
        if (whole <= 0) return 0.0
        return part.toDouble() / whole.toDouble()
    }

    /** 汇总一批分阶结果：成功样本按阶段计数，失败样本按错误码分组，互不混入。 */
    fun summarize(results: List<FoldLayerStepResult>): StepSummary {
        // 空列表直接返全零汇总；适用条件：台账尚未选入工件的空态。
        if (results.isEmpty()) {
            return StepSummary(0, 0, 0, emptyMap(), "", emptyMap())
        }
        // 成功与失败分流：成功进阶段表，失败进错误码表。
        val okList = results.filter { it.ok }
        val invalidList = results.filter { !it.ok }
        // 阶段分组：按中文名计数，便于台账直接按工序查看分布。
        val stageCounts = okList.groupingBy { it.stageZh }.eachCount()
        // 主阶：条数最多的阶段；并列时取阶段序靠前的，保证结果确定。
        val dominant = pickDominant(stageCounts)
        // 失败分组：按错误码累加，定位哪类非法入参最多。
        val invalidByCode = invalidList.groupingBy { it.code }.eachCount()
        // 汇总对象一次组装；字段与 StepSummary 注释一一对应。
        return StepSummary(
            total = results.size,
            okCount = okList.size,
            invalidCount = invalidList.size,
            stageCounts = stageCounts,
            dominantStage = dominant,
            invalidByCode = invalidByCode
        )
    }

    /** 主阶选取：取条数最大者；并列时按枚举阶序升序取先到者，避免次序随遍历抖动。 */
    private fun pickDominant(stageCounts: Map<String, Int>): String {
        // 空表返空串；有数据才进入比较。
        if (stageCounts.isEmpty()) return ""
        // 先按条数降序，条数相同按中文名升序，取第一条即确定主阶。
        return stageCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .first().key
    }

    /** 统计指定阶段的落阶条数；供测试与台账单独核对某一工序的工件量。 */
    fun countStage(results: List<FoldLayerStepResult>, stage: CutStage): Int {
        // 只数成功样本中阶段匹配的条目；失败样本已回退 DRAFT，不会误入统计。
        return results.count { it.ok && it.stage == stage }
    }

    /** 覆盖率：成功样本落到了多少个不同阶段；用于判断一批工序是否覆盖全流程。 */
    fun coveredStageCount(results: List<FoldLayerStepResult>): Int {
        // 去重后数阶段个数；失败样本不计入覆盖。
        return results.filter { it.ok }.map { it.stage }.distinct().size
    }

    /** 合格率：成功落阶占总数比值；空批次由 safeRatio 兜底返 0。 */
    fun passRatio(results: List<FoldLayerStepResult>): Double {
        // 分子成功条数，分母总条数；空批次返 0 而非 100%。
        return safeRatio(results.count { it.ok }, results.size)
    }

    /** 单阶段占比：某阶段条数占成功样本的比值；无成功样本返 0。 */
    fun stageShare(results: List<FoldLayerStepResult>, stage: CutStage): Double {
        // 分母取成功条数；阶段条数由 countStage 给出，除零在 safeRatio 内兜底。
        return safeRatio(countStage(results, stage), results.count { it.ok })
    }

    /** 统计某一错误码的失败条数；供台账单独核对某类非法入参的多少。 */
    fun countInvalidByCode(results: List<FoldLayerStepResult>, code: Int): Int {
        // 只数失败样本中错误码匹配的条目；成功样本 code 为 OK，不会误入。
        return results.count { !it.ok && it.code == code }
    }

    /** 平均阶序：成功样本阶段编号的均值；无成功样本返 0，用于比较整批工序偏重。 */
    fun averageStageCode(results: List<FoldLayerStepResult>): Double {
        // 先筛成功样本；失败样本回退 DRAFT，不计入均值避免拉低阶序。
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) return 0.0
        return okList.map { it.stage.code }.sum().toDouble() / okList.size
    }

    /** 流程完成度：已覆盖阶段数占五阶总数的比值；空批次返 0。 */
    fun completionRatio(results: List<FoldLayerStepResult>): Double {
        // 分子为覆盖阶段数，分母固定五阶；除零由 safeRatio 兜底（分母恒为正）。
        return safeRatio(coveredStageCount(results), CutStage.values().size)
    }

    /** 五阶序名出口：按工序先后排列；供台账固定列序展示阶段分布。 */
    fun orderedStageNames(): List<String> {
        // 枚举本身已按阶序定义，直接映射中文名即可。
        return CutStage.values().map { it.zh }
    }

    /** 失败率：失败样本占总数比值；与合格率互补，空批次返 0。 */
    fun invalidRatio(results: List<FoldLayerStepResult>): Double {
        // 分子失败条数，分母总条数；空批次不抛异常。
        return safeRatio(results.count { !it.ok }, results.size)
    }

    /** 最高阶段：成功样本中阶序最大者；空批次回退起稿。 */
    fun highestStage(results: List<FoldLayerStepResult>): CutStage {
        // 先筛成功样本；空集合回退 DRAFT，避免 maxOf 无元素异常。
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) return CutStage.DRAFT
        return okList.maxByOrNull { it.stage.code }?.stage ?: CutStage.DRAFT
    }

    /** 最低阶段：成功样本中阶序最小者；空批次回退起稿。 */
    fun lowestStage(results: List<FoldLayerStepResult>): CutStage {
        // 与 highestStage 对称；空集合同样回退 DRAFT。
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) return CutStage.DRAFT
        return okList.minByOrNull { it.stage.code }?.stage ?: CutStage.DRAFT
    }

    /** 失败摘要：按错误码聚合的不可变表；供报告直接引用，不暴露可变集合。 */
    fun invalidSummary(results: List<FoldLayerStepResult>): Map<Int, Int> {
        // 过滤失败样本后分组计数；成功样本不进摘要。
        return results.filter { !it.ok }.groupingBy { it.code }.eachCount()
    }

    /** 阶段序列表出口：成功样本落到的阶段按阶序升序排列，去重不重复。 */
    fun orderedStages(results: List<FoldLayerStepResult>): List<CutStage> {
        // 筛成功、取阶段、去重、按 code 升序；保证同批次多次读取次序稳定。
        return results.filter { it.ok }.map { it.stage }.distinct().sortedBy { it.code }
    }

    /** 边界对齐条数：落阶结果中折次恰为四条边界之一的样本数；供等值归属核对。 */
    fun boundaryAlignedCount(results: List<FoldLayerStepResult>): Int {
        // 边界常量与 StepSpec 对齐；逐结果比对紧邻边界，命中即计数。
        val boundaries = setOf(
            StepSpec.BOUNDARY_ONE,
            StepSpec.BOUNDARY_TWO,
            StepSpec.BOUNDARY_THREE,
            StepSpec.BOUNDARY_FOUR
        )
        return results.count { it.ok && boundaries.contains(it.nearestBoundary) }
    }

    /** 按工序序对齐的阶段条数表：五阶逐阶列出，未出现的阶段记 0，便于台账固定列序。 */
    fun orderedStageCounts(results: List<FoldLayerStepResult>): List<Pair<String, Int>> {
        // 先取固定五阶序名，再逐阶查计数；空阶段补零，不缺列。
        return orderedStageNames().map { zh ->
            zh to results.count { it.ok && it.stageZh == zh }
        }
    }
}
