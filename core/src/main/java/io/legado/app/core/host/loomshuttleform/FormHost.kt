package io.legado.app.core.host.loomshuttleform

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 核算结果包：错误码与结果对象成对返回，永远非空。
 *
 * 为什么不用 nullable stats：调用方拿到结果后只需判 [code]，
 * 不需要再做一层 null 检查，避免空态在界面层二次扩散。
 */
data class FormResult(
    val code: FormModel.FormCode,
    val stats: FormStats
)

/**
 * 批量汇总：一组构件核算后的总体指标，供清单页概览。
 *
 * 口径：
 * - [validCount] / [invalidCount] 通过校验与未通过的条数。
 * - [avgStrokeMm] 合法构件的平均有效冲程。
 * - [maxSwingMm] 合法构件中的最大纵向偏摆。
 * - [minMarginMm] 合法构件中的最小公差余量。
 * - [avgMarginRatio] 合法构件的平均余量率。
 * - [adequateCount] 余量非负、可装配的条数。
 */
data class FormSummary(
    val validCount: Int,
    val invalidCount: Int,
    val avgStrokeMm: Double,
    val maxSwingMm: Double,
    val minMarginMm: Double,
    val avgMarginRatio: Double,
    val adequateCount: Int,
    val adequateRatio: Double,
    val gradeACount: Int,
    val gradeBCount: Int,
    val gradeCCount: Int
)

/**
 * 构件核算 Host：输入公称尺寸与安装角，输出有效冲程、偏摆量、公差余量。
 *
 * 几何模型（平面投影）：
 * 安装角 θ 是构件轴线与投梭方向的夹角，角度制，内部先转弧度再取三角。
 * - 有效冲程 S = L·cosθ：投梭方向投影；θ=0 时 S=L，θ=90° 时 S≈0。
 * - 纵向偏摆 B_l = L·|sinθ|：垂直冲程方向的端点位移，角度越大偏摆越占空间。
 * - 横向偏摆 B_w = W·|sinθ|：宽度方向随角度侧向摆开的量。
 * - 公差余量 M = min(S, W) − B_l − 基准磨损裕量：先取可装空间较小者，
 *   再扣偏摆占用与固定磨损裕量；M 为负即角度超差，仍返回数值不抛异常。
 *
 * 本类为纯函数：无状态、无平台依赖，同一入参多次核算结果完全一致（幂等）。
 */
class FormHost {

    companion object {
        /** 基准磨损裕量：毫米，固定扣除在公差余量内，适用于常规金属梭件。 */
        const val WEAR_ALLOWANCE_MM: Double = 0.2
    }

    /** 主入口：先校验再投影；非法入参返回错误码与兜底零值对象。 */
    fun analyze(model: FormModel): FormResult {
        val code = model.validate()
        if (code != FormModel.FormCode.OK) {
            return FormResult(code, FormStats.invalid())
        }
        val stats = compute(model)
        return FormResult(FormModel.FormCode.OK, stats)
    }

    /** 裸值入口：把外部直接传入的三个数值组装成模型后走同一套校验与计算。 */
    fun analyzeRaw(lengthMm: Double, widthMm: Double, angleDeg: Double): FormResult {
        return analyze(FormModel(lengthMm, widthMm, angleDeg))
    }

    /**
     * 投影计算本体，抽成独立纯函数便于逐公式自测。
     *
     * 适用条件：调用前必须已通过 [FormModel.validate]；
     * 本函数不再重复校验，非法值传入会得到无工程意义的投影数。
     */
    private fun compute(model: FormModel): FormStats {
        val lengthMm = model.lengthMm
        val widthMm = model.widthMm
        val rad = model.angleInRadians()
        val cosA = cos(rad)
        val sinA = sin(rad)

        val stroke = lengthMm * cosA
        val swingLong = lengthMm * abs(sinA)
        val swingLat = widthMm * abs(sinA)
        val space = min(stroke, widthMm)
        val margin = space - swingLong - WEAR_ALLOWANCE_MM

        val area = stroke * widthMm
        val swingTotal = swingLong + swingLat
        val swingRatio = if (lengthMm > 0.0) swingLong / lengthMm else 0.0
        val marginRatio = if (space > 0.0) margin / space else 0.0
        val lossRatio = 1.0 - cosA

        return FormStats(
            effectiveStrokeMm = stroke,
            longitudinalSwingMm = swingLong,
            lateralSwingMm = swingLat,
            toleranceMarginMm = margin,
            angleDeg = model.angleDeg,
            projectedAreaMm2 = area,
            swingTotalMm = swingTotal,
            swingRatio = swingRatio,
            marginRatio = marginRatio,
            lossRatio = lossRatio,
            shapeLabel = model.shape().label,
            grade = FormStats.gradeOf(margin),
            note = FormStats.marginLabel(margin)
        )
    }

    /**
     * 批量核算：逐条独立核算，单条非法不影响其余条目。
     *
     * 为什么逐条隔离：构件清单中偶发脏数据不应拖垮整批排序或展示；
     * 返回顺序与入参顺序一致，便于上游按位回写。
     */
    fun analyzeAll(models: List<FormModel>): List<FormResult> =
        models.map { analyze(it) }

    /**
     * 批量汇总：在逐条核算结果上聚合总体指标。
     *
     * 聚合只统计合法条目：非法条目尺寸未参与投影，纳入平均会拉偏口径；
     * 非法条数单独列出，便于上游定位脏数据比例。
     */
    fun summarize(models: List<FormModel>): FormSummary {
        val results = analyzeAll(models)
        val valid = results.filter { it.code == FormModel.FormCode.OK }
        val invalid = results.size - valid.size
        if (valid.isEmpty()) {
            return FormSummary(0, invalid, 0.0, 0.0, 0.0, 0.0, 0, 0.0, 0, 0, 0)
        }
        val avgStroke = valid.map { it.stats.effectiveStrokeMm }.average()
        val maxSwing = valid.maxOf { it.stats.longitudinalSwingMm }
        val minMargin = valid.minOf { it.stats.toleranceMarginMm }
        val avgMarginRatio = valid.map { it.stats.marginRatio }.average()
        val adequate = valid.count { it.stats.isAdequate() }
        val gradeA = valid.count { it.stats.grade == "A" }
        val gradeB = valid.count { it.stats.grade == "B" }
        val gradeC = valid.count { it.stats.grade == "C" }
        val adequateRatio = adequate.toDouble() / valid.size
        return FormSummary(
            validCount = valid.size,
            invalidCount = invalid,
            avgStrokeMm = avgStroke,
            maxSwingMm = maxSwing,
            minMarginMm = minMargin,
            avgMarginRatio = avgMarginRatio,
            adequateCount = adequate,
            adequateRatio = adequateRatio,
            gradeACount = gradeA,
            gradeBCount = gradeB,
            gradeCCount = gradeC
        )
    }

    /**
     * 两条构件冲程差：正值表示前者冲程更长。
     *
     * 适用条件：两条均合法；任一非法返回 0，避免用兜底零值参与对比。
     */
    fun strokeDelta(a: FormModel, b: FormModel): Double {
        val ra = analyze(a)
        val rb = analyze(b)
        if (ra.code != FormModel.FormCode.OK || rb.code != FormModel.FormCode.OK) {
            return 0.0
        }
        return ra.stats.effectiveStrokeMm - rb.stats.effectiveStrokeMm
    }
}
