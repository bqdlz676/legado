package io.legado.app.core.host.coilbindstep

import kotlin.math.abs
import kotlin.math.isFinite

/**
 * 盘绳分阶 Host：把草绳直径判定到五道工序之一。
 * 适用条件：绳径单位厘米；分界值归属高阶（含边界），口径见模型常量注释。
 */
class CoilBindHost {

    /**
     * 分阶主入口。非有限值与负径返回错误码结果，不抛异常；
     * 正值一律落阶，即便超出常规范围也归入最接近的端点阶，不额外报错。
     */
    fun classify(input: CoilBindStepInput): CoilBindStepResult {
        val d = input.ropeDiameterCm

        if (!d.isFinite()) {
            return fail(CoilBindStepResult.CODE_NON_FINITE, "绳径非有限值", d)
        }
        if (d < 0.0) {
            return fail(CoilBindStepResult.CODE_NEGATIVE, "绳径不能为负", d)
        }

        val boundaryHit = isBoundary(d)
        val (index, key, name) = when {
            // 选草：小于第一道分界；不含边界 0.30（0.30 归高阶搓绳）。
            d < CoilBindStepResult.BOUNDARY_1 -> Triple(1, CoilBindStepResult.STEP_SELECTION, "选草")
            // 搓绳：[0.30, 0.60)，含 0.30，不含 0.60。
            d < CoilBindStepResult.BOUNDARY_2 -> Triple(2, CoilBindStepResult.STEP_TWISTING, "搓绳")
            // 盘底：[0.60, 1.00)，含 0.60，不含 1.00。
            d < CoilBindStepResult.BOUNDARY_3 -> Triple(3, CoilBindStepResult.STEP_BASE, "盘底")
            // 缠边：[1.00, 1.50)，含 1.00，不含 1.50。
            d < CoilBindStepResult.BOUNDARY_4 -> Triple(4, CoilBindStepResult.STEP_EDGE, "缠边")
            // 封顶：≥1.50，含上边界；更粗的绳也收口到此阶。
            else -> Triple(5, CoilBindStepResult.STEP_CAPPING, "封顶")
        }

        return CoilBindStepResult(
            valid = true,
            errorCode = CoilBindStepResult.CODE_OK,
            errorMessage = "ok",
            stepIndex = index,
            stepKey = key,
            stepName = name,
            ropeDiameterCm = d,
            boundaryHit = boundaryHit
        )
    }

    /** 判断是否恰落在四道分界值之一；容差内才算边界，供工艺记录标注临界料。 */
    private fun isBoundary(d: Double): Boolean {
        val eps = CoilBindStepResult.EPS
        return abs(d - CoilBindStepResult.BOUNDARY_1) <= eps ||
            abs(d - CoilBindStepResult.BOUNDARY_2) <= eps ||
            abs(d - CoilBindStepResult.BOUNDARY_3) <= eps ||
            abs(d - CoilBindStepResult.BOUNDARY_4) <= eps
    }

    /** 四道分界值清单：按从细到粗排列，供工艺文档与界面刻度统一引用。 */
    fun allBoundaries(): List<Double> {
        return listOf(
            CoilBindStepResult.BOUNDARY_1,
            CoilBindStepResult.BOUNDARY_2,
            CoilBindStepResult.BOUNDARY_3,
            CoilBindStepResult.BOUNDARY_4
        )
    }

    /**
     * 某一阶的绳径区间：闭/开口径与判定口径一致——下界含、上界不含，封顶阶无上界。
     * 入参序号越界时回 (0.0, 0.0)，不抛异常。
     */
    fun tierRange(stepIndex: Int): Pair<Double, Double> {
        return when (stepIndex) {
            1 -> 0.0 to CoilBindStepResult.BOUNDARY_1
            2 -> CoilBindStepResult.BOUNDARY_1 to CoilBindStepResult.BOUNDARY_2
            3 -> CoilBindStepResult.BOUNDARY_2 to CoilBindStepResult.BOUNDARY_3
            4 -> CoilBindStepResult.BOUNDARY_3 to CoilBindStepResult.BOUNDARY_4
            5 -> CoilBindStepResult.BOUNDARY_4 to Double.POSITIVE_INFINITY
            else -> 0.0 to 0.0
        }
    }

    /** 阶序前后相邻阶：首阶无前阶、末阶无后阶，对应位置记 0。 */
    fun adjacentSteps(stepIndex: Int): Pair<Int, Int> {
        val previous = if (stepIndex in 2..5) stepIndex - 1 else 0
        val next = if (stepIndex in 1..4) stepIndex + 1 else 0
        return previous to next
    }

    /** 阶名完整描述：把工序职责写成一句可读说明，供卡片与报告引用。 */
    fun describeStep(stepIndex: Int): String {
        return when (stepIndex) {
            1 -> "选草：拣出最细草料，剔除霉断与粗梗"
            2 -> "搓绳：细股拧合成绳坯，检查捻度均匀"
            3 -> "盘底：中等绳径铺出底面螺旋圈"
            4 -> "缠边：偏粗绳径包裹外圈，固定侧墙"
            5 -> "封顶：最粗绳径收口压顶，完成成型"
            else -> "未分阶"
        }
    }

    /** 是否落在首阶（选草）：便于前端做最细料的单独标记。 */
    fun isFirstStep(result: CoilBindStepResult): Boolean {
        return result.valid && result.stepIndex == 1
    }

    /** 是否落在末阶（封顶）：便于前端做成品端标记。 */
    fun isLastStep(result: CoilBindStepResult): Boolean {
        return result.valid && result.stepIndex == 5
    }

    /** 工序总数：固定五阶，供进度环与刻度条统一取档数。 */
    fun stepCount(): Int = 5

    /** 全部阶名（细→粗）：选草、搓绳、盘底、缠边、封顶，顺序即工艺流向。 */
    fun stepRoster(): List<String> {
        return listOf("选草", "搓绳", "盘底", "缠边", "封顶")
    }

    /**
     * 粗料优先排序：把有效结果按阶号从大到小排，末位是最细料。
     * 为什么不去重：排产要看每条料的去向，清单保留重复样本。
     */
    fun coarseToFine(results: List<CoilBindStepResult>): List<CoilBindStepResult> {
        return results.filter { it.valid }.sortedByDescending { it.stepIndex }
    }

    /** 单阶描述反查：给阶号返回该档绳径适用的草绳状态说明。 */
    fun tierCondition(stepIndex: Int): String {
        return when (stepIndex) {
            1 -> "细于 0.30cm，尚不能成绳，先拣草"
            2 -> "0.30~0.60cm，捻合成绳坯"
            3 -> "0.60~1.00cm，铺底圈"
            4 -> "1.00~1.50cm，包外圈"
            5 -> "1.50cm 以上，收口封顶"
            else -> "档位不明"
        }
    }

    /** 是否缠边阶：侧墙用料单独标记，便于和底、顶档区分排产。 */
    fun isEdgeStep(result: CoilBindStepResult): Boolean {
        return result.valid && result.stepIndex == 4
    }

    /** 非法结果构造器：stepIndex 归 0，避免上层误读成第一阶。 */
    private fun fail(code: Int, message: String, d: Double): CoilBindStepResult {
        return CoilBindStepResult(
            valid = false,
            errorCode = code,
            errorMessage = message,
            stepIndex = 0,
            stepKey = "",
            stepName = "",
            ropeDiameterCm = d,
            boundaryHit = false
        )
    }
}
