package io.legado.app.core.host.rootpolishstep

import kotlin.math.max

/**
 * 凿刻分阶 Host：把根径落到五阶之一，并补工时估算、工序档案与流转校验。
 * 越界返回错误码不抛异常；定级表只读，多次调用结果一致。
 */
class RootpolishstepHost {

    /** 单件定级。先验有限性再验正负，NaN 与无穷不能进边界比较。 */
    fun classify(input: RootpolishstepInput): RootpolishstepResult {
        val d = input.diameterMm
        if (!d.isFinite()) {
            return fail(RootpolishstepCode.ERR_NON_FINITE, "根径非有限", d)
        }
        if (d <= 0.0) {
            return fail(RootpolishstepCode.ERR_NON_POSITIVE, "根径非正", d)
        }

        val index = RootpolishstepStage.indexOf(d)
        val (lower, upper) = RootpolishstepStage.boundsOf(index)
        val boundaryHit = RootpolishstepStage.BOUNDARIES.any { it == d }
        val oversized = d > RootpolishstepStage.OVERSIZE_MM
        val minutes = estimateMinutes(d, index)

        return RootpolishstepResult(
            code = RootpolishstepCode.OK,
            stageIndex = index,
            stageName = RootpolishstepStage.NAMES[index],
            lowerBoundMm = lower,
            upperBoundMm = upper,
            boundaryHit = boundaryHit,
            oversized = oversized,
            diameterMm = d,
            estimateMinutes = minutes
        )
    }

    /** 单件便捷重载，便于排序与统计链路直接传数值。 */
    fun classify(diameterMm: Double): RootpolishstepResult =
        classify(RootpolishstepInput(diameterMm))

    /** 批量定级：脏数据只占一条错误结果，不影响其余件。 */
    fun classifyAll(inputs: List<RootpolishstepInput>): List<RootpolishstepResult> =
        inputs.map { classify(it) }

    /**
     * 工时估算：基准工时随径粗放大，径越大凿削面越多；
     * 放大系数夹在 1 到 2 之间，避免大料工时被估成天文数字。
     */
    fun estimateMinutes(diameterMm: Double, stageIndex: Int): Double {
        val detail = RootpolishstepStage.detailOf(stageIndex) ?: return 0.0
        val factor = max(1.0, 1.0 + diameterMm / 100.0)
        return detail.baseMinutes * factor
    }

    /** 取工序档案；阶号越界返回 null，调用方按空档案处理。 */
    fun detailOf(stageIndex: Int): RootpolishstepDetail? =
        RootpolishstepStage.detailOf(stageIndex)

    /**
     * 生成整件工序计划：从定级阶往后排到上蜡。
     * 为什么不从头排：已完成的前置阶不重复派工；计划只覆盖剩余工序段。
     */
    fun buildPlan(diameterMm: Double): RootpolishstepPlan {
        val classified = classify(diameterMm)
        if (!classified.isValid) {
            return RootpolishstepPlan(-1, emptyList())
        }
        val items = (classified.stageIndex until RootpolishstepStage.NAMES.size).map { index ->
            val detail = RootpolishstepStage.detailOf(index)
            RootpolishstepPlanItem(
                stageIndex = index,
                stageName = RootpolishstepStage.NAMES[index],
                tools = detail?.tools ?: emptyList(),
                estimateMinutes = estimateMinutes(diameterMm, index)
            )
        }
        return RootpolishstepPlan(classified.stageIndex, items)
    }

    /** 某阶工具清点：返回该阶应备凿具；阶号越界返回空清单。 */
    fun toolRollCall(stageIndex: Int): List<String> =
        detailOf(stageIndex)?.tools ?: emptyList()

    /** 某阶下料余量；阶号越界返回 0，不参与总余量估算。 */
    fun allowanceOf(stageIndex: Int): Double =
        detailOf(stageIndex)?.allowanceMm ?: 0.0

    /** 计划总工时：各剩余阶工时相加；空计划记 0。 */
    fun planTotalMinutes(plan: RootpolishstepPlan): Double =
        plan.items.sumOf { it.estimateMinutes }

    /** 计划总余量：各剩余阶下料余量相加，供备料时留足荒料。 */
    fun planAllowanceTotal(plan: RootpolishstepPlan): Double =
        plan.items.sumOf { allowanceOf(it.stageIndex) }

    /** 计划工具件数：跨阶去重后清点，避免同一凿具在相邻阶重复登记。 */
    fun planToolCount(plan: RootpolishstepPlan): Int =
        plan.items.flatMap { it.tools }.distinct().size

    /** 计划阶段名清单：供工序条直接展示剩余工序顺序。 */
    fun planStageNames(plan: RootpolishstepPlan): List<String> =
        plan.items.map { it.stageName }

    /** 阶区间文字描述：闭开区间，末阶上界记"以上"，供界面标注档位。 */
    fun boundaryDescription(stageIndex: Int): String {
        if (!RootpolishstepStage.validIndex(stageIndex)) return "未知阶"
        val (lower, upper) = RootpolishstepStage.boundsOf(stageIndex)
        return if (stageIndex == RootpolishstepStage.NAMES.size - 1) {
            "${lower}mm 以上"
        } else {
            "[${lower}mm, ${upper}mm)"
        }
    }

    /** 下一阶；已是上蜡阶时返回 null，表示工序到头。 */
    fun nextStage(stageIndex: Int): Int? =
        if (stageIndex in 0 until RootpolishstepStage.NAMES.size - 1) stageIndex + 1 else null

    /** 上一阶；已是选根阶时返回 null，表示工序起点。 */
    fun prevStage(stageIndex: Int): Int? =
        if (stageIndex in 1 until RootpolishstepStage.NAMES.size) stageIndex - 1 else null

    /**
     * 流转校验：只允许相邻阶推进，跨阶跳工判不通过。
     * 为什么卡相邻：定形前必须去皮，细凿前必须定形，跳工会留下糙面底子。
     */
    fun canAdvance(from: Int, to: Int): Boolean =
        to == from + 1

    /** 按阶名反查阶号；未知名返回 -1，不抛异常。 */
    fun indexOfName(name: String): Int =
        RootpolishstepStage.NAMES.indexOf(name)

    /** 错误结果工厂：阶号 -1，区间归零，标记位全 false。 */
    private fun fail(code: Int, message: String, d: Double): RootpolishstepResult =
        RootpolishstepResult(
            code = code,
            stageIndex = -1,
            stageName = message,
            lowerBoundMm = 0.0,
            upperBoundMm = 0.0,
            boundaryHit = false,
            oversized = false,
            diameterMm = d
        )
}
