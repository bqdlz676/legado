package io.legado.app.core.host.layercarvestep

// 分层刻阶编排层：入口校验 → 落阶判定 → 区间指标组装。
// 越界与非法入参返回错误码信封，不抛异常；判定口径全部写死在本文件。

/** 刻阶判定入口；无内部状态，同一刻深重复判定结果一致（幂等）。 */
class StepHost {

    /** 主入口：按刻深落入五阶之一。
     *  边界归属写死：恰在任一四档边界值的刻深归低阶（较浅一档）。
     *  理由：边界刻痕视为上一阶的最深处，估工从紧不从宽，
     *  避免同一深度在两阶重复计费；实现上用 `<=` 先命中低阶分支。 */
    fun classify(input: StepInput): StepResult {
        val depth = input.depth
        if (!depth.isFinite()) {
            return fail(StepCode.ERR_DEPTH_NON_FINITE, "刻深为 NaN 或无穷大，无法落阶", StepStatsCalculator.zero())
        }
        if (depth < 0.0) {
            return fail(StepCode.ERR_DEPTH_NEGATIVE, "刻深为负，与实际下刀方向不符", StepStatsCalculator.zero())
        }
        if (depth > StepBound.DEPTH_MAX) {
            return fail(
                StepCode.ERR_DEPTH_OVER_MAX,
                "刻深超过测量上限 ${StepBound.DEPTH_MAX} 毫米，疑为录入异常",
                StepStatsCalculator.zero()
            )
        }
        val index = when {
            depth <= StepBound.B1 -> 0
            depth <= StepBound.B2 -> 1
            depth <= StepBound.B3 -> 2
            depth <= StepBound.B4 -> 3
            else -> 4
        }
        val stats = StepStatsCalculator.forBand(index)
        val message = "刻深 ${depth} 毫米落入${stats.grade.label}阶"
        return StepResult(StepCode.OK, message, stats)
    }

    /** 便捷重载：直接传刻深数值，供脚本式调用与测试使用。 */
    fun classify(depth: Double): StepResult = classify(StepInput(depth))

    /** 落阶标签只读查询；非法入参回落留青标签，不抛异常。 */
    fun labelOf(depth: Double): String = classify(depth).stats.grade.label

    /** 落阶索引只读查询；-1 表示非法入参，供上层筛选坏记录。 */
    fun indexOf(depth: Double): Int {
        val result = classify(depth)
        return if (result.code == StepCode.OK) result.stats.bandIndex else -1
    }

    /** 边界归属口径说明：对外暴露为常量级文字，避免别处自行解释边界方向。 */
    fun boundaryRule(): String = "边界值归低阶：恰在 B1/B2/B3/B4 的刻深计入较浅一档"

    /** 批次汇总：逐条落阶后统计各阶计数、通过与退回件数、最深一阶。
     *  为什么在 Host 汇总：每条复用同一判定口径，汇总不另立阈值；
     *  空批次最深一阶回落留青，计数表初始化为全零阶。 */
    fun summarize(depths: List<Double>): StepBatchSummary {
        val counts = StepGrade.values().associateWith { 0 }.toMutableMap()
        var accepted = 0
        var rejected = 0
        var deepest = StepGrade.LIU_QING
        for (depth in depths) {
            val result = classify(depth)
            if (result.code == StepCode.OK) {
                accepted += 1
                val grade = result.stats.grade
                counts[grade] = (counts[grade] ?: 0) + 1
                if (grade.severity > deepest.severity) deepest = grade
            } else {
                rejected += 1
            }
        }
        return StepBatchSummary(
            total = depths.size,
            accepted = accepted,
            rejected = rejected,
            gradeCounts = counts,
            deepest = deepest
        )
    }

    /** 两条刻痕阶序比较：正数为前者更深，负数为更浅，零为同阶。
     *  仅比较阶序权重，不比较阶内具体刻深；阶内深浅由调用方自行取值。 */
    fun compare(left: Double, right: Double): Int {
        val l = classify(left)
        val r = classify(right)
        if (l.code != StepCode.OK || r.code != StepCode.OK) return 0
        return l.stats.grade.severity.compareTo(r.stats.grade.severity)
    }

    /** 批次最深一阶只读查询；空批次或全退回回落留青。 */
    fun deepest(depths: List<Double>): StepGrade = summarize(depths).deepest

    /** 刀具建议：按落阶返回常用刀具提示；非法刻痕回落平刀。 */
    fun suggestTool(depth: Double): String {
        val result = classify(depth)
        return if (result.code == StepCode.OK) result.stats.grade.tool else StepGrade.LIU_QING.tool
    }

    /** 描述只读查询：通过返回阶区间串，退回返回错误原因。 */
    fun describe(depth: Double): String {
        val result = classify(depth)
        return if (result.code == StepCode.OK) StepStatsCalculator.describe(result.stats) else result.message
    }

    /** 五阶标签只读列表：供界面与批量报表同源取阶名。 */
    fun gradeLabels(): List<String> = StepStatsCalculator.labels()

    /** 按阶计数：五阶初始化为零，退回件不计入任何阶。
     *  与 summarize 的计数表同源，单独暴露供界面画阶分布条。 */
    fun countByGrade(depths: List<Double>): Map<StepGrade, Int> = summarize(depths).gradeCounts

    /** 深浅比较只读判断：前者阶序更深返回真；任一非法返回假。 */
    fun isDeeper(left: Double, right: Double): Boolean = compare(left, right) > 0

    /** 通过件平均刻深：退回件不参与均值，空批次回落 0。
     *  均值只作复盘展示，落阶仍以单条刻深为准。 */
    fun averageAcceptedDepth(depths: List<Double>): Double {
        val accepted = depths.filter { classify(it).code == StepCode.OK }
        if (accepted.isEmpty()) return 0.0
        return accepted.sum() / accepted.size
    }

    /** 五阶刀具只读列表：与阶序一一对应，供题材选配刀具提示。 */
    fun gradeTools(): List<String> = StepGrade.values().map { it.tool }

    /** 五阶描述符只读列表：区间与刀具一次取全，供刻度条渲染复用。 */
    fun bandDescriptors(): List<StepBandDesc> = StepStatsCalculator.describeBands()

    /** 批次刻深极差只读查询；空批次回落 0。 */
    fun depthSpread(depths: List<Double>): Double = StepStatsCalculator.depthSpread(depths)

    /** 阶到刀具的对照只读表：供按阶查刀，键为阶枚举，值为刀具提示。 */
    fun toolsByGrade(): Map<StepGrade, String> =
        StepGrade.values().associate { it to it.tool }

    /** 通过件刻深清单只读查询：退回件剔除，供均值与极差复用同一过滤口径。 */
    fun acceptedDepths(depths: List<Double>): List<Double> =
        depths.filter { classify(it).code == StepCode.OK }

    /** 退回件数只读查询：总数减通过数，与 summarize 的 rejected 同源。 */
    fun rejectedCount(depths: List<Double>): Int =
        depths.size - acceptedDepths(depths).size

    /** 阶名到刀具的中文对照只读表：供界面按阶名直接取刀具提示。 */
    fun labelToolMap(): Map<String, String> =
        StepGrade.values().associate { it.label to it.tool }

    /** 四档边界只读列表透传：与 Stats 边界表同源，不在 Host 另写一份数值。 */
    fun boundaries(): List<Double> = StepStatsCalculator.boundaryList()

    /** 合法刻深只读判断：有限、非负且不超测量上限，供入口前置筛选用。 */
    fun validDepth(depth: Double): Boolean = classify(depth).code == StepCode.OK

    /** 统一失败信封：stats 回落零区间，保证上层拿到非空对象。 */
    private fun fail(code: Int, message: String, stats: StepStats): StepResult =
        StepResult(code = code, message = message, stats = stats)
}
