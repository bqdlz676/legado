package io.legado.app.core.host.needlemagnetstep

/**
 * 校针分阶 Host：按残余偏角判定五道工艺阶，给出边界命中标记与下一阶提示。
 *
 * 规则：
 * - 有限性校验先于比较：NaN / Inf 分别收口为错误码；
 * - 落阶按偏角绝对值，符号原样保留到结果；
 * - 边界归属：偏角 ≤ 上限归入该精阶，恰在边界记 boundaryHit；
 * - 全部失败路径返回确定错误对象，不抛异常。
 */
class NeedleMagnetStepHost {

    /** 主入口：对一条偏角做落阶判定。
     *  适用条件：偏角为有限实数；正负号不影响阶序。 */
    fun classify(errorDegrees: Double): NeedleMagnetStepResult {
        // 第一步：NaN 拦截。NaN 与任何值比较都为假，不拦会全部漏到初装阶。
        if (errorDegrees.isNaN()) {
            return NeedleMagnetStepResult.error(
                NeedleMagnetStepCode.ERR_NAN,
                NeedleMagnetStepSpec(errorDegrees)
            )
        }

        // 第二步：无穷大拦截。Inf 超出所有有限边界，单列错误码。
        if (!errorDegrees.isFinite()) {
            return NeedleMagnetStepResult.error(
                NeedleMagnetStepCode.ERR_INF,
                NeedleMagnetStepSpec(errorDegrees)
            )
        }

        // 取绝对值：东偏西偏只记方向，落阶看偏角大小。
        val absolute = kotlin.math.abs(errorDegrees)
        val boundaryHit = isAtBoundary(absolute)

        // 阶梯自精向粗逐级判断；≤ 上限即入本阶，边界值因此归精阶。
        val stage = stageForAbsolute(absolute)
        return NeedleMagnetStepResult.success(stage, absolute, errorDegrees, boundaryHit)
    }

    /** 按绝对值选阶：四档边界自上而下比较，先命中的精阶优先。
     *  为什么先比精阶：边界值归精阶，必须用 ≤ 在粗阶之前拦截。 */
    private fun stageForAbsolute(absolute: Double): NeedleMagnetStepStage {
        return when {
            absolute <= NeedleMagnetStepConstants.BOUNDARY_CALIBRATE ->
                NeedleMagnetStepStage.CALIBRATE
            absolute <= NeedleMagnetStepConstants.BOUNDARY_SEAL ->
                NeedleMagnetStepStage.SEAL
            absolute <= NeedleMagnetStepConstants.BOUNDARY_CENTER ->
                NeedleMagnetStepStage.CENTER
            absolute <= NeedleMagnetStepConstants.BOUNDARY_MAGNETIZE ->
                NeedleMagnetStepStage.MAGNETIZE
            else -> NeedleMagnetStepStage.SET_NEEDLE
        }
    }

    /** 边界命中判定：绝对值与四档边界之一在容差内相等即记为边界件。
     *  适用条件：偏角已校验为有限值。 */
    private fun isAtBoundary(absolute: Double): Boolean {
        val bounds = listOf(
            NeedleMagnetStepConstants.BOUNDARY_CALIBRATE,
            NeedleMagnetStepConstants.BOUNDARY_SEAL,
            NeedleMagnetStepConstants.BOUNDARY_CENTER,
            NeedleMagnetStepConstants.BOUNDARY_MAGNETIZE
        )
        return bounds.any { bound ->
            kotlin.math.abs(absolute - bound) <= NeedleMagnetStepConstants.BOUNDARY_EPS
        }
    }

    /** 下一精阶提示：返回阶序更前一阶的阶名；已至终校回落“已至终校”。
     *  适用条件：成功结果；错误结果回落空串。 */
    fun nextStageHint(result: NeedleMagnetStepResult): String {
        if (!result.ok) return ""
        if (result.stage == NeedleMagnetStepStage.CALIBRATE) return "已至终校"
        val finer = NeedleMagnetStepStage.values()
            .firstOrNull { it.order == result.stage.order - 1 }
        return finer?.label ?: "已至终校"
    }

    /** 阶序差：当前阶距终校还差几道；错误回落 -1。 */
    fun stepsToFinal(result: NeedleMagnetStepResult): Int {
        if (!result.ok) return -1
        return result.stage.order - NeedleMagnetStepStage.CALIBRATE.order
    }

    /** 幂等自检：同一偏角判两次，阶、绝对值、边界标记必须一致。 */
    fun sameInputTwice(errorDegrees: Double): Boolean {
        val first = classify(errorDegrees)
        val second = classify(errorDegrees)
        if (first.ok != second.ok || first.code != second.code) return false
        return first.stage == second.stage &&
            first.absoluteError == second.absoluteError &&
            first.boundaryHit == second.boundaryHit
    }

    /** 边界表：供注记层与测试层核对四档上限与归属口径。 */
    fun boundaryTable(): List<Pair<String, Double>> {
        return listOf(
            NeedleMagnetStepStage.CALIBRATE.label to NeedleMagnetStepConstants.BOUNDARY_CALIBRATE,
            NeedleMagnetStepStage.SEAL.label to NeedleMagnetStepConstants.BOUNDARY_SEAL,
            NeedleMagnetStepStage.CENTER.label to NeedleMagnetStepConstants.BOUNDARY_CENTER,
            NeedleMagnetStepStage.MAGNETIZE.label to NeedleMagnetStepConstants.BOUNDARY_MAGNETIZE
        )
    }
}
