package io.legado.app.core.host.doorknockerform

import kotlin.math.PI
import kotlin.math.abs

/**
 * 铺首形制计算 Host。
 * 设计原则：纯函数、无平台依赖；任何非法入参都以错误码回退，不抛异常、不除零。
 * 适用条件：三径单位均为毫米，材料按纯铜密度折算；旧制单位请先在调用侧换算。
 */
object DoorknockerFormHost {

    /** 先查 NaN：NaN 与任何数比较都为 false，必须用 isNaN 显式拦截，否则会漏进区间判断。 */
    private fun hasNaN(faceDia: Double, ringDia: Double, barDia: Double): Boolean {
        return faceDia.isNaN() || ringDia.isNaN() || barDia.isNaN()
    }

    /**
     * 校验三径合法性，返回错误码；FORM_OK 表示可进入计算。
     * 校验顺序：先 NaN，再逐项区间，最后几何关系；先报最靠前的硬伤，便于定位来料问题。
     */
    fun validate(faceDia: Double, ringDia: Double, barDia: Double): Int {
        if (hasNaN(faceDia, ringDia, barDia)) {
            return FORM_ERR_NAN
        }
        if (faceDia < FACE_MIN || faceDia > FACE_MAX) {
            return FORM_ERR_FACE
        }
        if (ringDia < RING_MIN || ringDia > RING_MAX) {
            return FORM_ERR_RING
        }
        if (barDia < BAR_MIN || barDia > BAR_MAX) {
            return FORM_ERR_BAR
        }
        // 几何关系一：圆杆截面径不得大于环径，否则环身无法弯成圈。
        if (barDia >= ringDia) {
            return FORM_ERR_RELATION
        }
        // 几何关系二：环径宽出兽面不得超过一成二，超出则环身出盘、敲击无依托。
        if (ringDia > faceDia * RING_OVER_FACE) {
            return FORM_ERR_RELATION
        }
        return FORM_OK
    }

    /**
     * 衔环自重（克）：按圆环体（torus）折算。
     * 中径周长 πD，截面面积 π(d/2)²，体积 = 周长 × 截面面积；毫米先换厘米再乘密度。
     * 除零防护：环径或截面径非正时直接回 0，不进入体积公式。
     */
    fun torusWeightG(ringDia: Double, barDia: Double): Double {
        if (ringDia <= 0.0 || barDia <= 0.0) {
            return 0.0
        }
        val ringCm = ringDia / 10.0
        val barCm = barDia / 10.0
        val sectionArea = PI * (barCm / 2.0) * (barCm / 2.0)
        val meanCircumference = PI * ringCm
        val volumeCm3 = meanCircumference * sectionArea
        return volumeCm3 * COPPER_DENSITY
    }

    /**
     * 兽面估重（克）：按扁圆柱折算。
     * 厚度取兽面径的 FACE_THICK_RATIO，嵌入门板部分不计外露；同样毫米换厘米后乘密度。
     * 除零防护：兽面径非正时回 0。
     */
    fun beastWeightG(faceDia: Double): Double {
        if (faceDia <= 0.0) {
            return 0.0
        }
        val faceCm = faceDia / 10.0
        val thickCm = faceDia * FACE_THICK_RATIO / 10.0
        val radiusCm = faceCm / 2.0
        val volumeCm3 = PI * radiusCm * radiusCm * thickCm
        return volumeCm3 * COPPER_DENSITY
    }

    /** 叩击面宽度：圆杆接触弧投影，取截面径的 STRIKE_FACE_RATIO；截面径非正时回 0。 */
    fun strikeWidthMm(barDia: Double): Double {
        if (barDia <= 0.0) {
            return 0.0
        }
        return barDia * STRIKE_FACE_RATIO
    }

    /** 门板额定承重：以兽面径为锚固基准，每毫米挂 ANCHOR_PER_MM 千克；径非正时回 0。 */
    fun panelLoadKg(faceDia: Double): Double {
        if (faceDia <= 0.0) {
            return 0.0
        }
        return faceDia * ANCHOR_PER_MM
    }

    /**
     * 安全裕度：额定承重 / 挂重（兽面 + 衔环，克换千克）。
     * 分母为零或负时回 0，避免除零；裕度小于 1 表示超挂，需加大兽面径或减薄环身。
     */
    fun safetyMargin(panelLoadKg: Double, ringG: Double, beastG: Double): Double {
        val loadKg = (ringG + beastG) / 1000.0
        if (panelLoadKg <= 0.0 || loadKg <= 0.0) {
            return 0.0
        }
        return panelLoadKg / loadKg
    }

    /** 错误码转中文说明，供结果 message 与台账留档；未登记码值归为未知错误。 */
    fun messageOf(status: Int): String {
        return when (status) {
            FORM_OK -> "形制合法"
            FORM_ERR_FACE -> "兽面径越界，需在 $FACE_MIN–$FACE_MAX 毫米之间"
            FORM_ERR_RING -> "环径越界，需在 $RING_MIN–$RING_MAX 毫米之间"
            FORM_ERR_BAR -> "截面径越界，需在 $BAR_MIN–$BAR_MAX 毫米之间"
            FORM_ERR_NAN -> "入参含 NaN，无法计算"
            FORM_ERR_RELATION -> "几何关系不成立：截面径须小于环径，环径不得宽出兽面一成二"
            else -> "未知形制错误"
        }
    }

    /** 主入口：校验通过才计算物理量；任一硬伤回退为零值结果，错误码与原因一并带出。 */
    fun compute(input: DoorknockerFormInput): DoorknockerFormResult {
        return compute(input.faceDia, input.ringDia, input.barDia)
    }

    /** 便捷重载：直接传三径，避免调用方先造输入对象。 */
    fun compute(faceDia: Double, ringDia: Double, barDia: Double): DoorknockerFormResult {
        val status = validate(faceDia, ringDia, barDia)
        if (status != FORM_OK) {
            return DoorknockerFormResult(
                status = status,
                weightG = 0.0,
                strikeWidthMm = 0.0,
                panelLoadKg = 0.0,
                margin = 0.0,
                beastWeightG = 0.0,
                message = messageOf(status)
            )
        }
        val ringG = torusWeightG(ringDia, barDia)
        val beastG = beastWeightG(faceDia)
        val loadKg = panelLoadKg(faceDia)
        val margin = safetyMargin(loadKg, ringG, beastG)
        return DoorknockerFormResult(
            status = FORM_OK,
            weightG = ringG,
            strikeWidthMm = strikeWidthMm(barDia),
            panelLoadKg = loadKg,
            margin = margin,
            beastWeightG = beastG,
            message = messageOf(FORM_OK)
        )
    }

    /** 判定结果是否合法：供统计层分流，避免重复做区间判断。 */
    fun isValid(result: DoorknockerFormResult): Boolean {
        return result.status == FORM_OK
    }

    /** 超挂判定：裕度小于 1 即门板挂重超过额定承重，需在选型记录中标注。 */
    fun isOverloaded(result: DoorknockerFormResult): Boolean {
        return result.status == FORM_OK && result.margin < 1.0
    }

    /** 数值贴近度自检：两结果重量差在 1e-6 克内视为一致，供幂等与等值归属测试使用。 */
    fun closeEnough(a: Double, b: Double): Boolean {
        return abs(a - b) <= 1e-6
    }

    /** 环内径（毫米）：中径减截面径；截面径不小于中径时回 0，避免出现负径。 */
    fun innerDiaMm(ringDia: Double, barDia: Double): Double {
        if (ringDia <= 0.0 || barDia <= 0.0 || barDia >= ringDia) {
            return 0.0
        }
        return ringDia - barDia
    }

    /** 环外径（毫米）：中径加截面径；入参非正时回 0，供范模外放余量核算。 */
    fun outerDiaMm(ringDia: Double, barDia: Double): Double {
        if (ringDia <= 0.0 || barDia <= 0.0) {
            return 0.0
        }
        return ringDia + barDia
    }

    /** 兽面投影面积（平方毫米）：按圆面积折算，供单位面积挂重与板面受压核算。 */
    fun faceAreaMm2(faceDia: Double): Double {
        if (faceDia <= 0.0) {
            return 0.0
        }
        val radius = faceDia / 2.0
        return PI * radius * radius
    }

    /**
     * 单位兽面面积挂重（克每平方毫米）：挂重（兽面 + 衔环）/ 投影面积。
     * 面积为零时回 0，禁止除零；数值偏大说明锚固面偏小，需加大兽面径。
     */
    fun loadPerAreaMm2(ringG: Double, beastG: Double, faceDia: Double): Double {
        val area = faceAreaMm2(faceDia)
        if (area <= 0.0) {
            return 0.0
        }
        return (ringG + beastG) / area
    }

    /** 三径几何自洽复核：截面径小于环径且环径未宽出兽面一成二，与 validate 口径一致。 */
    fun geometryConsistent(faceDia: Double, ringDia: Double, barDia: Double): Boolean {
        if (barDia >= ringDia) {
            return false
        }
        return ringDia <= faceDia * RING_OVER_FACE
    }
}
