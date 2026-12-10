package io.legado.app.core.host.mineshaftform

import kotlin.math.PI
import kotlin.math.min

/**
 * 矿硐形制计算宿主：把硐径、硐深、支护密度折算成断面面积、通风量与可采体积。
 * 为什么单独成层：校验、常量口径与估算公式集中在此，Model 只承载数据，Stats 只做累加，
 * 便于史志注记场景下逐段复算而不互相耦合。
 */
class MineshaftformHost {

    /**
     * 设计风速：米每秒。取浅巷常设的低速通风口径 0.5 m/s。
     * 适用条件：只用于把断面面积换算成示意通风量；若日后有实测风速，应替换本常量而非改公式。
     */
    private val designWindSpeed: Double = 0.5

    /**
     * 每架支护在每米巷道中占用的体积份额：0.02 表示一架棚架占该米巷道两成体积口径的百分二。
     * 为什么按份额而非绝对尺寸：史志常缺木梁尺寸，份额口径能在残缺记述下保持可算。
     */
    private val frameSharePerUnit: Double = 0.02

    /**
     * 支护占用份额上限：0.25。超过四分之一即视为支护过密、可采空间被严重挤占，按上限截断。
     * 适用条件：防止支护密度极大时可采体积被算成负值或趋近于零。
     */
    private val occupancyCap: Double = 0.25

    /**
     * 单架坑木定额：立方米每架。用于由棚架架数估算坑木体积，属史志注记的示意口径。
     */
    private val timberPerFrame: Double = 0.02

    /**
     * 主入口：由三条形制参数估算一条矿硐。
     * 越界口径：返回带错误码的确定结果，绝不抛异常；数值字段在非法时给 0.0 兜底。
     */
    fun evaluate(input: FormInput): FormResult {
        // 先排非有限值：NaN 与正负无穷一旦参与乘法会把结果污染成 NaN，必须在公式之前拦截
        if (!input.diameter.isFinite() || !input.depth.isFinite() || !input.supportDensity.isFinite()) {
            return FormResult(0.0, 0.0, 0.0, FormIssues.NON_FINITE, "含 NaN 或无穷值，无法估算形制")
        }
        // 硐径非正：断面无从成立，直接兜底为零结果，避免半径平方后仍给出虚面积
        if (input.diameter <= 0.0) {
            return FormResult(0.0, 0.0, 0.0, FormIssues.BAD_DIAMETER, "硐径小于等于零，断面不成立")
        }
        // 硐深非正：巷道没有走向长度，可采体积为零；通风量仍按断面口径但整体记为非法
        if (input.depth <= 0.0) {
            return FormResult(0.0, 0.0, 0.0, FormIssues.BAD_DEPTH, "硐深小于等于零，巷道不成立")
        }
        // 支护密度非正：解释为无支护并退回默认口径；错误码提示来源记述缺失
        val density = if (input.supportDensity <= 0.0) 0.0 else input.supportDensity
        val densityFlag = if (input.supportDensity <= 0.0) FormIssues.BAD_DENSITY else FormIssues.OK

        // 圆形断面面积：π·r²，r=d/2；除以常数 2，不存在除零风险
        val radius = input.diameter / 2.0
        val area = PI * radius * radius

        // 通风量：断面面积乘设计风速；风速为正的常量，口径稳定
        val ventilation = area * designWindSpeed

        // 支护占用份额：密度乘单架份额，再截断到上限；保证可采系数落在 (0, 1] 区间
        val occupancy = min(occupancyCap, density * frameSharePerUnit)
        val recoverableCoefficient = 1.0 - occupancy

        // 可采矿石体积：断面面积乘硐深乘可采系数；三者皆为有限正值，结果必为有限正数
        val oreVolume = area * input.depth * recoverableCoefficient

        val message = if (densityFlag == FormIssues.OK) "形制估算有效" else "支护密度缺失，按无支护兜底"
        return FormResult(area, ventilation, oreVolume, densityFlag, message)
    }

    /**
     * 便捷重载：直接传三条数值，内部组装为输入对象，便于注记脚本逐条调用。
     */
    fun evaluate(diameter: Double, depth: Double, supportDensity: Double): FormResult {
        return evaluate(FormInput(diameter, depth, supportDensity))
    }

    /**
     * 批量估算：逐条求值后原样交回清单；单条非法不影响其余条目。
     * 为什么不在此处聚合：判定与统计分层，单条结果可独立用于注记条目。
     */
    fun evaluateBatch(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { evaluate(it) }
    }

    /**
     * 断面附属性几何：周长、侧壁面积、棚架架数与坑木体积。
     * 适用条件：只在输入有效时计算；非法输入返回全零几何对象，不抛异常。
     */
    fun geometry(input: FormInput): FormGeometry {
        val result = evaluate(input)
        if (!result.isOk) {
            return FormGeometry(0.0, 0.0, 0, 0.0)
        }
        // 圆形断面周长：π·d；直径已由校验保证为正有限值
        val perimeter = PI * input.diameter
        // 侧壁面积：周长乘硐深，反映巷道岩壁暴露面规模
        val wallArea = perimeter * input.depth
        // 棚架架数：密度乘硐深，四舍五入取整；架数为非负整数
        val supports = (input.supportDensity * input.depth).toInt().coerceAtLeast(0)
        // 坑木体积：架数乘单架定额；密度为零时架数为零，坑木体积亦为零
        val timber = supports * timberPerFrame
        return FormGeometry(perimeter, wallArea, supports, timber)
    }

    /**
     * 两条结果对照：算面积比、体积比并指出体量较优一方。
     * 分母为零时比值兜底为零；两条都无效时较优标识为空串。
     */
    fun compare(left: FormResult, right: FormResult): FormComparison {
        val areaRatio = if (right.area > 0.0) left.area / right.area else 0.0
        val volumeRatio = if (right.oreVolume > 0.0) left.oreVolume / right.oreVolume else 0.0
        val largerId = when {
            left.oreVolume > right.oreVolume -> "left"
            right.oreVolume > left.oreVolume -> "right"
            else -> "tie"
        }
        val note = when (largerId) {
            "left" -> "左条可采体积较大"
            "right" -> "右条可采体积较大"
            "tie" -> "两条体量持平"
            else -> "两条均无效，无法对照"
        }
        return FormComparison(
            leftArea = left.area,
            rightArea = right.area,
            areaRatio = areaRatio,
            leftVolume = left.oreVolume,
            rightVolume = right.oreVolume,
            volumeRatio = volumeRatio,
            largerId = largerId,
            note = note
        )
    }

    /**
     * 逐条列出输入命中的问题码：全通过返回空清单，便于注记表一次性标注全部残误。
     * 顺序与校验顺序一致：非有限值优先，其次硐径、硐深、支护密度。
     */
    fun issues(input: FormInput): List<Int> {
        val codes = mutableListOf<Int>()
        if (!input.diameter.isFinite() || !input.depth.isFinite() || !input.supportDensity.isFinite()) {
            codes.add(FormIssues.NON_FINITE)
        }
        if (input.diameter.isFinite() && input.diameter <= 0.0) {
            codes.add(FormIssues.BAD_DIAMETER)
        }
        if (input.depth.isFinite() && input.depth <= 0.0) {
            codes.add(FormIssues.BAD_DEPTH)
        }
        if (input.supportDensity.isFinite() && input.supportDensity <= 0.0) {
            codes.add(FormIssues.BAD_DENSITY)
        }
        return codes
    }

    /**
     * 人读描述：把结果与问题码拼成一句注记用语，无效条目注明问题类别。
     */
    fun describe(result: FormResult): String {
        if (result.isOk) {
            return "断面 %.2f 平方米，可采体积 %.2f 立方米".format(result.area, result.oreVolume)
        }
        return "估算未通过：${FormIssues.labelOf(result.errorCode)}"
    }

    /**
     * 可采系数：扣除支护占用后剩余的体积比例；非法输入返回零系数，不参与体积折算。
     */
    fun recoverableCoefficient(input: FormInput): Double {
        val result = evaluate(input)
        if (!result.isOk) return 0.0
        // 密度非正按无支护计，与主估算口径保持一致
        val density = if (input.supportDensity <= 0.0) 0.0 else input.supportDensity
        val occupancy = min(occupancyCap, density * frameSharePerUnit)
        return 1.0 - occupancy
    }

    /**
     * 估算棚架架数：直接复用几何口径的架数字段；非法输入返回零架。
     */
    fun supportFrameCount(input: FormInput): Int {
        return geometry(input).supportCount
    }

    /**
     * 断面规模档名：按直径分小、中、大三档，供注记条目粗分等次。
     * 阈值口径：2 米以下小断面，2 到 4 米中断面，4 米以上大断面。
     */
    fun sectionSizeLabel(diameter: Double): String {
        if (!diameter.isFinite() || diameter <= 0.0) return "断面不明"
        return when {
            diameter < 2.0 -> "小断面"
            diameter <= 4.0 -> "中断面"
            else -> "大断面"
        }
    }

    /**
     * 校验入口：只返回是否有效，不含数值，供注记表单在提交前前置拦截非法条目。
     */
    fun isValid(input: FormInput): Boolean = evaluate(input).isOk

    /**
     * 复核口径常量：供 Stats 与测试引用，避免各文件手抄风速与上限。
     */
    internal fun designWindSpeed(): Double = designWindSpeed

    /**
     * 复核支护占用上限：边界测试据此断言截断行为。
     */
    internal fun occupancyCap(): Double = occupancyCap
}
