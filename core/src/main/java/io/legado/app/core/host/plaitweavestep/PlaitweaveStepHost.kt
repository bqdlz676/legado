package io.legado.app.core.host.plaitweavestep

import kotlin.math.abs
import kotlin.math.isNaN

/**
 * 编辫分阶判定入口（Host 层）。
 *
 * 归属规则写死：各档区间为左闭右开 [下界, 上界)，恰在边界值上的茎径归入高阶。
 * 理由：茎径达到边界即视为够格升入下一阶；草茎浸泡失水后会微缩，
 * 按初始粗度归高阶更稳妥，也避免同一根草在相邻两阶之间反复跳变。
 */
class PlaitweaveStepHost {

    /** 按茎径落阶。 */
    fun classify(input: PlaitweaveStepInput): PlaitweaveStepResult {
        val d = input.diameterMm

        if (d.isNaN()) {
            return fail(PlaitweaveStepConst.CODE_NAN, "茎径为 NaN，无法落阶")
        }
        if (d <= 0.0) {
            return fail(PlaitweaveStepConst.CODE_NON_POSITIVE, "茎径须为正数")
        }
        if (d > PlaitweaveStepConst.MAX_STEM_MM) {
            return fail(PlaitweaveStepConst.CODE_OVER, "茎径超出分阶上限")
        }

        val hit = hitsBoundary(d)
        val step = when {
            d < PlaitweaveStepConst.BAND_1 -> PlaitStep.SORT
            d < PlaitweaveStepConst.BAND_2 -> PlaitStep.SOAK
            d < PlaitweaveStepConst.BAND_3 -> PlaitStep.START
            d < PlaitweaveStepConst.BAND_4 -> PlaitStep.BRAID
            else -> PlaitStep.EDGE
        }

        val (lower, upper) = boundsOf(step)
        val route = routeFrom(step)

        return PlaitweaveStepResult(
            code = PlaitweaveStepConst.CODE_OK,
            message = "落入${step.label}阶",
            step = step,
            index = step.code,
            lowerMm = lower,
            upperMm = upper,
            hitBoundary = hit,
            route = route,
            valid = true
        )
    }

    /** 批量落阶：逐条独立判定。 */
    fun classifyBatch(inputs: List<PlaitweaveStepInput>): List<PlaitweaveStepResult> {
        val out = ArrayList<PlaitweaveStepResult>(inputs.size)
        for (item in inputs) {
            out.add(classify(item))
        }
        return out
    }

    /** 判断是否恰在四条边界之一上（容差内视为命中）。 */
    private fun hitsBoundary(d: Double): Boolean {
        val bands = listOf(
            PlaitweaveStepConst.BAND_1,
            PlaitweaveStepConst.BAND_2,
            PlaitweaveStepConst.BAND_3,
            PlaitweaveStepConst.BAND_4
        )
        for (b in bands) {
            if (abs(d - b) <= PlaitweaveStepConst.EPSILON) {
                return true
            }
        }
        return false
    }

    /** 各阶上下界；收边阶上界取正无穷，由上层展示时换成“以上”。 */
    private fun boundsOf(step: PlaitStep): Pair<Double, Double> {
        return when (step) {
            PlaitStep.SORT -> 0.0 to PlaitweaveStepConst.BAND_1
            PlaitStep.SOAK -> PlaitweaveStepConst.BAND_1 to PlaitweaveStepConst.BAND_2
            PlaitStep.START -> PlaitweaveStepConst.BAND_2 to PlaitweaveStepConst.BAND_3
            PlaitStep.BRAID -> PlaitweaveStepConst.BAND_3 to PlaitweaveStepConst.BAND_4
            PlaitStep.EDGE -> PlaitweaveStepConst.BAND_4 to Double.POSITIVE_INFINITY
        }
    }

    /** 剩余工序路线：从当前阶（含）往后排到收边。 */
    private fun routeFrom(step: PlaitStep): List<String> {
        val all = PlaitStep.labels()
        return all.subList(step.code, all.size)
    }

    /** 失败兜底：阶次记选草，区间记首档，路线留空，字段不置 null。 */
    private fun fail(code: Int, message: String): PlaitweaveStepResult {
        return PlaitweaveStepResult(
            code = code,
            message = message,
            step = PlaitStep.SORT,
            index = -1,
            lowerMm = 0.0,
            upperMm = PlaitweaveStepConst.BAND_1,
            hitBoundary = false,
            route = emptyList(),
            valid = false
        )
    }

    /** 全量阶次区间表：五档自上而下列出，供排工与核对边界归属。 */
    fun bandTable(): List<StepBand> {
        val bands = ArrayList<StepBand>(PlaitStep.entries.size)
        for (step in PlaitStep.entries) {
            val (lower, upper) = boundsOf(step)
            bands.add(StepBand(lower, upper, step, step.label))
        }
        return bands
    }

    /** 下一阶；已是收边阶则停在收边，不返回 null。 */
    fun nextOf(step: PlaitStep): PlaitStep {
        val nextCode = (step.code + 1).coerceAtMost(PlaitStep.EDGE.code)
        return PlaitStep.entries.first { it.code == nextCode }
    }

    /** 批量落阶并按阶计数；无效条目不进计数。 */
    fun stageCounts(inputs: List<PlaitweaveStepInput>): Map<PlaitStep, Int> {
        val counts = HashMap<PlaitStep, Int>()
        for (r in classifyBatch(inputs)) {
            if (r.valid) {
                counts[r.step] = (counts[r.step] ?: 0) + 1
            }
        }
        return counts
    }

    /** 结果可读描述：阶名加区间口径，无效条目只回失败说明。 */
    fun describe(result: PlaitweaveStepResult): String {
        if (!result.valid) {
            return result.message
        }
        return "${result.step.label}阶（${result.lowerMm}–${result.upperMm} 毫米）"
    }
}
