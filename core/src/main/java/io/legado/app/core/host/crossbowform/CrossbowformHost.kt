package io.legado.app.core.host.crossbowform

import kotlin.math.max
import kotlin.math.sqrt

/**
 * 弩身形制推算入口：输入弩臂长、弓弦长、张弦力，输出弓面跨距、上弦余量、理论有效射程。
 * 设计取向：纯函数、不抛异常、越界只回状态码；同一入参重复调用结果一致（幂等）。
 */
class CrossbowformHost {

    /**
     * 主推算方法：先做数值合法性与量程校验，再按等腰三角几何推跨距、拱高、余量与射程。
     * 为什么校验顺序与几何装配收口在这一个入口：脏值先于量程、三角闭合最后判定，
     * 外部不另拼拱高/射程公式，避免各调用方对臂弦力边界与不闭合条目各写一套口径。
     * 校验顺序：先 NaN/Inf，再臂长，再弦长，再张弦力；先拦脏值，避免后续除零与开方出脏量。
     */
    fun compute(limbLength: Double, stringLength: Double, drawForce: Double): CrossbowformModel {
        if (!usableNumber(limbLength) || !usableNumber(stringLength) || !usableNumber(drawForce)) {
            return fail(limbLength, stringLength, drawForce, FORM_ERR_NUMERIC)
        }
        if (limbLength < LIMB_MIN || limbLength > LIMB_MAX) {
            return fail(limbLength, stringLength, drawForce, FORM_ERR_LIMB)
        }
        if (stringLength < STRING_MIN || stringLength > STRING_MAX) {
            return fail(limbLength, stringLength, drawForce, FORM_ERR_STRING)
        }
        if (drawForce < FORCE_MIN || drawForce > FORCE_MAX) {
            return fail(limbLength, stringLength, drawForce, FORM_ERR_FORCE)
        }
        if (stringLength > 2.0 * limbLength) {
            return fail(limbLength, stringLength, drawForce, FORM_ERR_GEOM)
        }

        // 弓面跨距：两梢直线间距，弦拉直系于梢端，近似取弦长；适用条件为弦长落在量程内。
        val span = stringLength

        // 拱高：等腰三角拱高 = sqrt(臂长² - (跨距/2)²)；三角不闭合时臂长已被前置校验守住，
        // 取 max(0, …) 兜底浮点误差，开方不出负数。
        val halfSpan = span / 2.0
        val braceHeight = sqrt(max(0.0, limbLength * limbLength - halfSpan * halfSpan))

        // 上弦预紧余量：两臂合拢总长减弦长；余量为正才说明弦比臂短、上弦吃紧。
        val stringMargin = 2.0 * limbLength - stringLength

        // 理论有效射程：张弦力乘拱高比再乘折算系数；臂长已由下限 20.0 守住为正，除以臂长不可能除零。
        val effectiveRange = drawForce * (braceHeight / limbLength) * RANGE_FACTOR

        return CrossbowformModel(
            limbLength = limbLength,
            stringLength = stringLength,
            span = span,
            braceHeight = braceHeight,
            stringMargin = stringMargin,
            effectiveRange = effectiveRange,
            drawForce = drawForce,
            code = FORM_OK,
            message = formMessageOf(FORM_OK)
        )
    }

    // 批量推算：逐条落模型；批量方法本身不抛异常，单条非法不影响其余条目。
    fun computeBatch(items: List<Triple<Double, Double, Double>>): List<CrossbowformModel> {
        val out = ArrayList<CrossbowformModel>()
        for (item in items) {
            out.add(compute(item.first, item.second, item.third))
        }
        return out
    }

    // 非法条目回包：推算字段全部落零，保留原始入参与错误码，便于台账复核。
    private fun fail(
        limbLength: Double,
        stringLength: Double,
        drawForce: Double,
        code: Int
    ): CrossbowformModel {
        return CrossbowformModel(
            limbLength = limbLength,
            stringLength = stringLength,
            drawForce = drawForce,
            span = 0.0,
            braceHeight = 0.0,
            stringMargin = 0.0,
            effectiveRange = 0.0,
            code = code,
            message = formMessageOf(code)
        )
    }

    // 三段校验合一：按臂、弦、力顺序取首个非零错误码，全过再验三角闭合；不抛异常。
    fun validate(limbLength: Double, stringLength: Double, drawForce: Double): Int {
        val limbCheck = limbCode(limbLength)
        if (limbCheck != FORM_OK) return limbCheck
        val stringCheck = stringCode(stringLength)
        if (stringCheck != FORM_OK) return stringCheck
        val forceCheck = forceCode(drawForce)
        if (forceCheck != FORM_OK) return forceCheck
        if (stringLength > 2.0 * limbLength) return FORM_ERR_GEOM
        return FORM_OK
    }

    // 弓面跨距推算：仅合法弦长参与；非法弦长回落零，不把脏几何量带进下料单。
    fun spanOf(stringLength: Double): Double {
        if (stringCode(stringLength) != FORM_OK) return 0.0
        return stringLength
    }

    // 上弦余量推算：臂长与弦长均合法才相减；任一非法回落零，守住负余量污染统计。
    fun marginOf(limbLength: Double, stringLength: Double): Double {
        if (limbCode(limbLength) != FORM_OK || stringCode(stringLength) != FORM_OK) return 0.0
        return 2.0 * limbLength - stringLength
    }

    // 射程估算：力、拱高比、系数相乘；臂长非正回落零，守住除零。
    fun rangeOf(drawForce: Double, braceHeight: Double, limbLength: Double): Double {
        if (forceCode(drawForce) != FORM_OK || limbLength <= 0.0) return 0.0
        if (!usableNumber(braceHeight) || braceHeight < 0.0) return 0.0
        return drawForce * (braceHeight / limbLength) * RANGE_FACTOR
    }

    // 批量挑有效条目：统计与排产只取合法形制，非法条目留在原批备查。
    fun validOnly(items: List<CrossbowformModel>): List<CrossbowformModel> {
        val out = ArrayList<CrossbowformModel>()
        for (item in items) {
            if (item.isValid()) {
                out.add(item)
            }
        }
        return out
    }

    // 量程自检：给定臂长、弦长、力是否同时落在合法区间，供外部预检复用。
    fun inRange(limbLength: Double, stringLength: Double, drawForce: Double): Boolean {
        return usableNumber(limbLength) && usableNumber(stringLength) && usableNumber(drawForce) &&
            limbLength >= LIMB_MIN && limbLength <= LIMB_MAX &&
            stringLength >= STRING_MIN && stringLength <= STRING_MAX &&
            drawForce >= FORCE_MIN && drawForce <= FORCE_MAX
    }
}
