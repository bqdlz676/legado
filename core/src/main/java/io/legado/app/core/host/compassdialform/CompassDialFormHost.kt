package io.legado.app.core.host.compassdialform

/**
 * 盘面形制 Host：按入参几何量推算每刻弧长、字圈环宽、盘面面积。
 *
 * 规则：
 * - 校验先于几何：盘径有限性、正负、上下限，圈数与刻度数正整数与上限依次拦截；
 * - 除零保护：圈数、刻度数为零在除法之前已被正数校验收口，几何式不再判零；
 * - 全部失败路径返回错误码对象，不向调用方抛异常。
 */
class CompassDialFormHost {

    /** 主入口：对一条形制入参做几何推算。
     *  适用条件：盘径有限为正且在上下限内，圈数与刻度数为正整数且未超上限。 */
    fun evaluate(spec: CompassDialFormSpec): CompassDialFormResult {
        // 第一步：盘径 NaN 拦截。NaN 参与四则运算会把所有几何量染成 NaN，必须最先拦。
        if (spec.diameterMm.isNaN()) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_DIAMETER_NAN, spec)
        }

        // 第二步：盘径无穷大拦截。Inf 会让面积溢出为 Inf，不属于可加工件。
        if (!spec.diameterMm.isFinite()) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_DIAMETER_INF, spec)
        }

        // 第三步：盘径正负拦截。直径为零构不成圆面，负值无几何意义。
        if (spec.diameterMm <= 0.0) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_DIAMETER_NONPOS, spec)
        }

        // 第三步补：盘径低于工艺下限（极微件），交兜底包另作处置。
        if (spec.diameterMm < CompassDialFormConstants.MIN_DIAMETER_MM) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_DIAMETER_NONPOS, spec)
        }

        // 第四步：盘径上限拦截。超出上限的极巨件交兜底包另作处置。
        if (spec.diameterMm > CompassDialFormConstants.MAX_DIAMETER_MM) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_DIAMETER_TOO_LARGE, spec)
        }

        // 第五步：圈数校验。圈数非正则半径方向无法均分，先于除法拦截除零。
        if (spec.ringCount <= 0) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_RING_INVALID, spec)
        }

        // 第六步：圈数上限校验。字圈过窄则刻字不可辨，工艺上不接受。
        if (spec.ringCount > CompassDialFormConstants.MAX_RING_COUNT) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_RING_TOO_MANY, spec)
        }

        // 第七步：刻度数校验。刻度数为零时每刻弧长算式触发除零，必须先拦。
        if (spec.tickCount <= 0) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_TICK_INVALID, spec)
        }

        // 第八步：刻度数上限校验。刻线过密会糊成整圈，不具可读性。
        if (spec.tickCount > CompassDialFormConstants.MAX_TICK_COUNT) {
            return CompassDialFormResult.error(CompassDialFormCode.ERR_TICK_TOO_MANY, spec)
        }

        // 几何推算：先取半径，再依次推周长、每刻弧长、环宽、面积。
        val measure = computeMeasure(spec)
        return CompassDialFormResult.success(spec, measure)
    }

    /** 几何推算：全部量由半径与盘径一次导出，浮点运算不做舍入，保留原值供注记层取用。
     *  适用条件：入参已通过正数与上限校验，除法分母均不为零。 */
    private fun computeMeasure(spec: CompassDialFormSpec): CompassDialFormMeasure {
        val radius = spec.diameterMm / 2.0
        val circumference = kotlin.math.PI * spec.diameterMm
        // 每刻弧长 = 圆周长 ÷ 刻度数；分母已由正数校验保证非零。
        val arcPerTick = circumference / spec.tickCount.toDouble()
        // 字圈环宽 = 半径 ÷ 圈数；半径方向按圈数均分，分母非零。
        val ringWidth = radius / spec.ringCount.toDouble()
        // 盘面面积 = π × 半径²；半径已为正，面积必为正。
        val area = kotlin.math.PI * radius * radius
        return CompassDialFormMeasure(
            radiusMm = radius,
            circumferenceMm = circumference,
            arcPerTickMm = arcPerTick,
            ringWidthMm = ringWidth,
            dialAreaMm2 = area
        )
    }

    /** 幂等自检：同一入参推算两次，各几何量必须逐项相等。
     *  为什么要自检：几何式只依赖入参，无内部随机与时序状态，两次结果应严格一致。 */
    fun sameInputTwice(spec: CompassDialFormSpec): Boolean {
        val first = evaluate(spec)
        val second = evaluate(spec)
        if (first.ok != second.ok || first.code != second.code) return false
        return first.measure == second.measure
    }

    /** 刻线密度：每毫米弧长上的刻度数，供注记层比较盘面疏密。
     *  适用条件：成功结果；失败回落 0.0。 */
    fun tickDensity(result: CompassDialFormResult): Double {
        if (!result.ok || result.measure.arcPerTickMm <= 0.0) return 0.0
        return result.spec.tickCount.toDouble() / result.measure.circumferenceMm
    }

    /** 环带层数：即圈数，直接回传入参，便于注记层按层数分组。 */
    fun ringLayerCount(result: CompassDialFormResult): Int {
        return result.spec.ringCount
    }

    /** 每圈刻度数：刻度数 / 圈数；分母非正回落 0.0。
     *  适用条件：成功结果；供注记层比较各圈刻度疏密。 */
    fun ticksPerRing(result: CompassDialFormResult): Double {
        if (!result.ok || result.spec.ringCount <= 0) return 0.0
        return result.spec.tickCount.toDouble() / result.spec.ringCount.toDouble()
    }

    /** 字圈占半径比：环宽 / 半径；失败或半径非正回落 0.0。
     *  为什么用比值而非绝对值：不同盘径的字圈宽窄要归一后才可比。 */
    fun ringWidthShare(result: CompassDialFormResult): Double {
        if (!result.ok || result.measure.radiusMm <= 0.0) return 0.0
        return result.measure.ringWidthMm / result.measure.radiusMm
    }

    /** 几何摘要：一行人读注记，列出面积、弧长与环宽。
     *  适用条件：成功结果；失败回落空串，不拼接错误量。 */
    fun geometrySummary(result: CompassDialFormResult): String {
        if (!result.ok) return ""
        return "面积${result.measure.dialAreaMm2} 平方毫米，" +
            "每刻弧长${result.measure.arcPerTickMm} 毫米，" +
            "字圈环宽${result.measure.ringWidthMm} 毫米"
    }
}
