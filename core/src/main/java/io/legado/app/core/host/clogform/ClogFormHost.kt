package io.legado.app.core.host.clogform

import kotlin.math.min
import kotlin.math.sqrt

/**
 * 屐板形制宿主：把校验口径与几何折算接成一条纯计算链路。
 * 宿主无内部可变状态，同一份输入重复调用结果一致（幂等）；
 * 不抛异常、不返 null，非法入参走零值回执。
 */
class ClogFormHost {

    /** 主入口：收规约好的输入，出形制结果。 */
    fun evaluate(input: ClogFormInput): ClogFormResult {
        val code = ClogFormValidator.validate(input)
        if (code != FormCode.OK) {
            // 非法支路：几何量全部钳 0，避免脏面积流入排料；理由码一并带出。
            return invalidResult(code)
        }
        val tread = treadArea(input.length, input.width)
        val contact = contactArea(input.length, input.width)
        val vol = volume(input.length, input.width, input.toothHeight)
        return ClogFormResult(
            treadArea = tread,
            contactArea = contact,
            volume = vol,
            code = FormCode.OK,
            reason = ClogFormValidator.reasonOf(FormCode.OK)
        )
    }

    /** 便捷重载：散装三参先包成输入对象，便于上层按位置传参。 */
    fun evaluate(length: Double, width: Double, toothHeight: Double): ClogFormResult {
        return evaluate(ClogFormInput(length, width, toothHeight))
    }

    /**
     * 踏面面积 = 屐长 × 屐宽。
     * 适用条件：只描述脚板着地投影，不含齿体；校验通过后长宽皆为正有限值，无除零与负面积风险。
     */
    fun treadArea(length: Double, width: Double): Double {
        return length * width
    }

    /**
     * 齿底接触面积 = 齿对数 × 单齿齿厚 × 单齿齿宽。
     * 齿厚沿屐长方向按板长比例取，齿宽沿屐宽方向按板宽比例取；
     * 双齿前后分列，故接触面积是单齿底面积的两倍。
     */
    fun contactArea(length: Double, width: Double): Double {
        val toothDepth = length * ClogFormSpec.TOOTH_DEPTH_RATIO
        val toothWidth = width * ClogFormSpec.TOOTH_WIDTH_RATIO
        return ClogFormSpec.TOOTH_PAIR_COUNT * toothDepth * toothWidth
    }

    /**
     * 需木料体积 = 板体体积 + 齿体体积。
     * 板体 = 踏面面积 × 板厚定值；齿体 = 齿底接触面积 × 齿高。
     * 板厚不随齿高变化：板是承力基面，齿是磨耗件，两路体积分开折算便于后续单算换齿料。
     */
    fun volume(length: Double, width: Double, toothHeight: Double): Double {
        val boardVolume = treadArea(length, width) * ClogFormSpec.BOARD_THICKNESS
        val toothVolume = contactArea(length, width) * toothHeight
        return boardVolume + toothVolume
    }

    /** 板体体积：只算脚板承力层，供单独核算板材采购量。 */
    fun boardVolume(length: Double, width: Double): Double {
        return treadArea(length, width) * ClogFormSpec.BOARD_THICKNESS
    }

    /** 齿体体积：只算双齿磨耗件，供单独核算换齿备料。 */
    fun toothVolume(length: Double, width: Double, toothHeight: Double): Double {
        return contactArea(length, width) * toothHeight
    }

    /**
     * 踏面周长 = 2×(长+宽)。
     * 适用条件：用于估算板边倒角与上漆边线长度；不参与面积体积折算。
     */
    fun treadPerimeter(length: Double, width: Double): Double {
        return 2.0 * (length + width)
    }

    /**
     * 最短边：取长、宽、齿高三者最小者。
     * 适用条件：工艺排料时先看最短边是否够料；返回值非负，空态由上层另拦。
     */
    fun shortestEdge(length: Double, width: Double, toothHeight: Double): Double {
        return min(min(length, width), toothHeight)
    }

    /**
     * 板型档位：按屐长归 紧凑 / 标准 / 长身三档。
     * 档位只作工艺注记，不改变几何量；阈值接 ClogFormSpec 常量，便于上层对照排产。
     */
    fun boardClass(length: Double): String = when {
        length < ClogFormSpec.BOARD_CLASS_SHORT -> "紧凑"
        length <= ClogFormSpec.BOARD_CLASS_STANDARD -> "标准"
        else -> "长身"
    }

    /** 组装非法回执：几何量钳 0，理由码由校验器给出；集中一处避免各支路各造零值。 */
    private fun invalidResult(code: FormCode): ClogFormResult {
        return ClogFormResult(
            treadArea = 0.0,
            contactArea = 0.0,
            volume = 0.0,
            code = code,
            reason = ClogFormValidator.reasonOf(code)
        )
    }

    /** 板型长宽比：长除以宽；宽为 0 时校验已先拦，此处仍判零返 1.0 兜底。 */
    fun aspectRatio(length: Double, width: Double): Double {
        if (width == 0.0) return 1.0
        return length / width
    }

    /** 踏面对角线：勾股定理取长方对角线，供料幅下料对照。 */
    fun treadDiagonal(length: Double, width: Double): Double {
        return sqrt(length * length + width * width)
    }

    /**
     * 承重扩散比 = 踏面面积 / 齿底接触面积。
     * 比值越大说明板面把体重摊得越开；齿底面积为 0 时返 0.0，不除零。
     */
    fun loadSpread(length: Double, width: Double): Double {
        val contact = contactArea(length, width)
        if (contact == 0.0) return 0.0
        return treadArea(length, width) / contact
    }

    /** 板厚定值出口：供备料单独核算板层用料，不随齿高变动。 */
    fun boardThickness(): Double = ClogFormSpec.BOARD_THICKNESS

    /** 屐齿对数出口：双齿口径供接触面积与齿体体积对账。 */
    fun toothPairCount(): Int = ClogFormSpec.TOOTH_PAIR_COUNT

    /** 形制口径摘要：把关键比例与定值拼成一行注记，落档备查。 */
    fun specSummary(): String {
        return "板厚 ${ClogFormSpec.BOARD_THICKNESS}mm；齿厚比 ${ClogFormSpec.TOOTH_DEPTH_RATIO}；" +
            "齿宽比 ${ClogFormSpec.TOOTH_WIDTH_RATIO}；齿对数 ${ClogFormSpec.TOOTH_PAIR_COUNT}"
    }

    /** 出形制报告：几何回执与字段评估一次打包，避免上层分次调用漏对账。 */
    fun report(input: ClogFormInput): FormReport {
        val result = evaluate(input)
        val assessment = FormAssessor.assess(input)
        return FormReport(input = input, result = result, assessment = assessment)
    }

    /** 批量评估：逐条走同一校验折算链路，顺序与入参一致，不并发不排序。 */
    fun evaluateBatch(inputs: List<ClogFormInput>): List<ClogFormResult> {
        return inputs.map { evaluate(it) }
    }

    /** 单齿底面积：齿厚乘齿宽，供单齿备料对照双齿总账。 */
    fun singleToothBase(length: Double, width: Double): Double {
        val toothDepth = length * ClogFormSpec.TOOTH_DEPTH_RATIO
        val toothWidth = width * ClogFormSpec.TOOTH_WIDTH_RATIO
        return toothDepth * toothWidth
    }
}
