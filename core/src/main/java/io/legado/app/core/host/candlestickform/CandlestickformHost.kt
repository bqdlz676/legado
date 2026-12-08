package io.legado.app.core.host.candlestickform

import kotlin.math.atan
import kotlin.math.isFinite
import kotlin.math.min
import kotlin.math.toDegrees

/**
 * 烛台形制推算入口。
 *
 * 为什么用“校验先行、推算在后”的两段式：非法尺寸一旦进入几何公式，
 * 容易产出负重心、虚角这类看似有数实则失真的结果；先把脏数据挡在门外，
 * 公式分支里就不必到处打补丁。
 *
 * 适用条件：桌面台式铜锡烛台；输入单位毫米；只做工况注记级估算，
 * 不替代实物配重与防倾覆试验。
 */
class CandlestickformHost {

    /**
     * 推算单座烛台的重心高度、稳定角与可承蜡烛直径上限。
     *
     * @param baseD    座盘径（毫米）
     * @param shaftH   立杆高（毫米，自座盘顶面到插座底面）
     * @param socketD  烛插座径（毫米，承蜡内孔径）
     * @return 确定的 FormResult；任何越界情形都回写错误码，不抛异常、不除零。
     */
    fun evaluate(baseD: Double, shaftH: Double, socketD: Double): FormResult {
        // 第一步：有限性检查。NaN 与无穷大若进入比较和乘法，会把后面的判定全部带偏，
        // 因此排在最前，统一归为 ERR_NAN。
        if (!baseD.isFinite() || !shaftH.isFinite() || !socketD.isFinite()) {
            return fail(FormCode.ERR_NAN, "入参含 NaN 或无穷大，无法推算形制", baseD, shaftH, socketD)
        }

        // 第二步：非正与贴零检查。顺序上先盘、再杆、后插座，错误码与部件一一对应，
        // 便于台账按部件返工；EPS 容差把“0.0000001”这类录入抖动判成非正。
        if (baseD <= FormLimit.EPS) {
            return fail(FormCode.ERR_BASE, "座盘径非正或贴零，底盘无法立足", baseD, shaftH, socketD)
        }
        if (shaftH <= FormLimit.EPS) {
            return fail(FormCode.ERR_SHAFT, "立杆高非正或贴零，不构成立式烛台", baseD, shaftH, socketD)
        }
        if (socketD <= FormLimit.EPS) {
            return fail(FormCode.ERR_SOCKET, "烛插座径非正或贴零，无法承蜡", baseD, shaftH, socketD)
        }

        // 第三步：超上限检查。极巨件超出简化模型覆盖范围，直接按越界处理，
        // 不继续放大重心与角度，避免给出误导性的稳定结论。
        if (baseD > FormLimit.BASE_MAX || shaftH > FormLimit.SHAFT_MAX || socketD > FormLimit.SOCKET_MAX) {
            return fail(FormCode.ERR_OVERSIZE, "尺寸超出工艺上限，属极巨件", baseD, shaftH, socketD)
        }

        // 第四步：相对质量模型。三件（座盘、立杆、插座）质量按几何比例估算：
        // 座盘是等厚圆盘，质量随直径平方；立杆是细杆，质量随高度并略随底盘径收窄；
        // 插座是顶部小盘，质量随孔径平方。这里只需相对比例，故省略密度与绝对厚度。
        val baseThickness = baseD * FormLimit.BASE_THICK_RATIO
        val massBase = baseD * baseD
        val massShaft = shaftH * baseD * FormMassRatio.SHAFT_FACTOR
        val massSocket = socketD * socketD * FormMassRatio.SOCKET_FACTOR
        val massTotal = massBase + massShaft + massSocket

        // 除零保护：三件质量之和若贴零，重心高度无定义，回写座盘错误码而非崩溃。
        if (massTotal <= FormLimit.EPS) {
            return fail(FormCode.ERR_BASE, "等效质量贴零，重心高度无定义", baseD, shaftH, socketD)
        }

        // 各件重心高度：底盘在半厚处，立杆在半高处，插座在杆顶。
        val heightBase = baseThickness / 2.0
        val heightShaft = shaftH / 2.0
        val heightSocket = shaftH
        val cgHeight = (massBase * heightBase + massShaft * heightShaft + massSocket * heightSocket) / massTotal

        // 第五步：稳定角。简化为重心投影不越底盘边缘的临界倾角：
        // tan θ = 底盘半径 / 重心高度；θ 自竖直方向起算。重心越高、底盘越小，角度越窄。
        if (cgHeight <= FormLimit.EPS) {
            return fail(FormCode.ERR_BASE, "重心高度贴零，稳定角无定义", baseD, shaftH, socketD)
        }
        val baseRadius = baseD / 2.0
        val stabilityAngleDeg = toDegrees(atan(baseRadius / cgHeight))

        // 第六步：可承蜡烛直径上限，取两道约束的较小值：
        // 套接约束——蜡烛须穿过两侧装配间隙；稳定约束——蜡烛宽不过底盘经验比例，
        // 顶部过宽会把整体重心投影推出底盘边缘。
        val fitDiameter = socketD - 2.0 * FormLimit.SOCKET_CLEARANCE
        if (fitDiameter <= FormLimit.EPS) {
            return fail(FormCode.ERR_SOCKET, "插座内径扣减间隙后贴零，套接不上蜡烛", baseD, shaftH, socketD)
        }
        val stableDiameter = baseD * FormLimit.CANDLE_STABLE_RATIO
        val candleDiamMax = min(fitDiameter, stableDiameter)

        return FormResult(
            code = FormCode.OK,
            message = "形制推算有效",
            baseD = baseD,
            shaftH = shaftH,
            socketD = socketD,
            cgHeight = cgHeight,
            stabilityAngleDeg = stabilityAngleDeg,
            candleDiamMax = candleDiamMax,
            baseThickness = baseThickness,
            massBase = massBase,
            massShaft = massShaft,
            massSocket = massSocket,
            massTotal = massTotal
        )
    }

    /**
     * 批量推算：逐件调用单座口径，保持单件错误语义不变。
     * 适用条件：台账批量入注；列表为空时返回空表，不抛异常。
     */
    fun evaluateAll(inputs: List<Triple<Double, Double, Double>>): List<FormResult> {
        val out = ArrayList<FormResult>(inputs.size)
        for (item in inputs) {
            out.add(evaluate(item.first, item.second, item.third))
        }
        return out
    }

    /**
     * 生成单件台账一句话注记。
     * 为什么单独提供：界面与报告需要人读摘要，数值字段仍在 FormResult 里供机器取用，
     * 文字描述不参与计算，避免两套口径漂移。
     */
    fun describe(result: FormResult): String {
        if (!result.valid) {
            return "形制未通过：${result.message}"
        }
        return "重心${round2(result.cgHeight)}mm，稳定角${round2(result.stabilityAngleDeg)}°，" +
            "可承蜡烛直径≤${round2(result.candleDiamMax)}mm"
    }

    /** 统一构造非法结果：字段安全归零，保留原始入参便于追溯。 */
    private fun fail(
        code: Int,
        message: String,
        baseD: Double,
        shaftH: Double,
        socketD: Double
    ): FormResult {
        return FormResult(
            code = code,
            message = message,
            baseD = baseD,
            shaftH = shaftH,
            socketD = socketD,
            cgHeight = 0.0,
            stabilityAngleDeg = 0.0,
            candleDiamMax = 0.0,
            baseThickness = 0.0,
            massBase = 0.0,
            massShaft = 0.0,
            massSocket = 0.0,
            massTotal = 0.0
        )
    }

    /** 保留两位小数的展示口径；不参与推算，只影响 describe 文字。 */
    private fun round2(value: Double): Double {
        return Math.round(value * 100.0) / 100.0
    }

    /**
     * 单件三件质量分解。
     * 为什么单独出表：重心由质量分布决定，分解表能回查重心偏高来自哪一件；
     * 占比之和应为 1.0，总质量贴零时各项占比归零，不做除法。
     */
    fun massBreakdown(result: FormResult): List<FormBreakdown> {
        val parts = listOf(
            "底盘" to result.massBase,
            "立杆" to result.massShaft,
            "插座" to result.massSocket
        )
        val out = ArrayList<FormBreakdown>(parts.size)
        for ((label, mass) in parts) {
            val share = if (result.massTotal > FormLimit.EPS) mass / result.massTotal else 0.0
            out.add(FormBreakdown(label, mass, share))
        }
        return out
    }

    /**
     * 校验给定蜡烛能否套接该烛台。
     * 判定口径：蜡烛直径须同时小于套接上限与稳定上限，即 result.candleDiamMax；
     * 非法形制直接判不可套接，不放宽到默认值。
     */
    fun socketFit(candleDiameter: Double, result: FormResult): Boolean {
        if (!result.valid || !candleDiameter.isFinite() || candleDiameter <= FormLimit.EPS) {
            return false
        }
        return candleDiameter <= result.candleDiamMax + FormLimit.EPS
    }

    /**
     * 稳定角余量：当前稳定角占九十度竖直量程的比例，0–1。
     * 用途：横向对比多件烛台的抗倾能力；越接近 1 余量越大。非法件返回 0.0。
     */
    fun stabilityMargin(result: FormResult): Double {
        if (!result.valid) {
            return 0.0
        }
        return result.stabilityAngleDeg / 90.0
    }

    /**
     * 综合形制画像判定。
     * 规则：稳定角小于 20° 判底盘弱；重心高于杆高三分之二判头重；其余判稳妥。
     * 阈值是经验注记口径，写死在方法内便于回源；非法件返回头重，避免误标稳妥。
     */
    fun verdict(result: FormResult): FormVerdict {
        if (!result.valid) {
            return FormVerdict.TOP_HEAVY
        }
        if (result.stabilityAngleDeg < 20.0) {
            return FormVerdict.WEAK_BASE
        }
        if (result.shaftH > FormLimit.EPS && result.cgHeight > result.shaftH * 2.0 / 3.0) {
            return FormVerdict.TOP_HEAVY
        }
        return FormVerdict.STABLE
    }
}
