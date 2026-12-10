package io.legado.app.core.host.palmfanform

import kotlin.math.ceil
import kotlin.math.PI

/**
 * 扇面形制推算入口：输入扇面径、柄长、扇骨数，输出面积、需蒲叶张数、握持力臂。
 * 设计取向：纯函数、不抛异常、越界只回状态码；同一入参重复调用结果一致（幂等）。
 */
class PalmfanformHost {

    // 主推算方法：先做数值合法性与量程校验，再按半圆盘几何推面积与力臂。
    // 校验顺序：先 NaN/Inf，再扇面径，再柄长，再扇骨数；先拦脏值，避免后续除零。
    fun compute(diameter: Double, handle: Double, ribs: Int): PalmfanformModel {
        if (!usableNumber(diameter) || !usableNumber(handle)) {
            return fail(diameter, handle, ribs, FORM_ERR_NUMERIC)
        }
        if (diameter < DIAMETER_MIN || diameter > DIAMETER_MAX) {
            return fail(diameter, handle, ribs, FORM_ERR_DIAMETER)
        }
        if (handle < HANDLE_MIN || handle > HANDLE_MAX) {
            return fail(diameter, handle, ribs, FORM_ERR_HANDLE)
        }
        if (ribs < RIBS_MIN || ribs > RIBS_MAX) {
            return fail(diameter, handle, ribs, FORM_ERR_RIBS)
        }

        // 半径由扇面径折半；径已被下限 1.0 守住，半径恒为正，后续除法不可能除零。
        val radius = diameter / 2.0

        // 扇面面积：半圆盘面积 0.5·π·r²；适用条件为扇面径落在常规量程内。
        val area = HALF_DISK_FACTOR * PI * radius * radius

        // 需蒲叶张数：面积除以单叶净有效覆盖面积，向上取整；
        // 为什么取整向上：蒲叶不能裁成负张数，少一张就拼不满包边，宁可备叶不可缺叶。
        val leafCount = ceil(area / LEAF_AREA_CM2).toInt()

        // 握持力臂：手握柄尾，扇面重心在半圆盘质心处，力臂 = 柄长 + 质心横向偏移；
        // 质心偏移 = (4/(3π))·r，沿扇面对称轴指向扇缘。
        val arm = handle + HALF_DISK_CENTER_RATIO * radius

        return PalmfanformModel(
            diameter = diameter,
            handle = handle,
            ribs = ribs,
            area = area,
            leafCount = leafCount,
            arm = arm,
            code = FORM_OK,
            message = formMessageOf(FORM_OK)
        )
    }

    // 批量推算：逐条落模型；批量方法本身不抛异常，单条非法不影响其余条目。
    fun computeBatch(items: List<Triple<Double, Double, Int>>): List<PalmfanformModel> {
        val out = ArrayList<PalmfanformModel>()
        for (item in items) {
            out.add(compute(item.first, item.second, item.third))
        }
        return out
    }

    // 非法条目回包：推算字段全部落零，保留原始入参与错误码，便于台账复核。
    private fun fail(
        diameter: Double,
        handle: Double,
        ribs: Int,
        code: Int
    ): PalmfanformModel {
        return PalmfanformModel(
            diameter = diameter,
            handle = handle,
            ribs = ribs,
            area = 0.0,
            leafCount = 0,
            arm = 0.0,
            code = code,
            message = formMessageOf(code)
        )
    }

    // 三段校验合一：按径、柄、骨顺序取首个非零错误码，全过回 OK；不抛异常。
    fun validate(diameter: Double, handle: Double, ribs: Int): Int {
        val diameterCheck = diameterCode(diameter)
        if (diameterCheck != FORM_OK) return diameterCheck
        val handleCheck = handleCode(handle)
        if (handleCheck != FORM_OK) return handleCheck
        return ribsCode(ribs)
    }

    // 弧长推算：仅合法径参与；非法径回落零，不把脏几何量带进下料单。
    fun arcLength(diameter: Double): Double {
        if (diameterCode(diameter) != FORM_OK) return 0.0
        return Math.PI * diameter / 2.0
    }

    // 用料张数推算：面积除以单叶净面积向上取整；面积非正回落零张。
    fun leafBudget(area: Double): Int {
        if (area <= 0.0) return 0
        return ceil(area / LEAF_AREA_CM2).toInt()
    }

    // 批量挑有效条目：统计与排产只取合法形制，非法条目留在原批备查。
    fun validOnly(items: List<PalmfanformModel>): List<PalmfanformModel> {
        val out = ArrayList<PalmfanformModel>()
        for (item in items) {
            if (item.isValid()) {
                out.add(item)
            }
        }
        return out
    }

    // 量程自检：给定径与柄长是否同时落在合法区间，供外部预检复用。
    fun inRange(diameter: Double, handle: Double): Boolean {
        return usableNumber(diameter) && usableNumber(handle) &&
            diameter >= DIAMETER_MIN && diameter <= DIAMETER_MAX &&
            handle >= HANDLE_MIN && handle <= HANDLE_MAX
    }
}
