package io.legado.app.core.host.palmfanform

// 状态码口径：0 为有效形制；非零为各类越界或非法入参，Host 一律回模型而不抛异常。
// 为什么用状态码而不是异常：形制注记要先落库再排产，越界条目必须保留原始入参与判读说明。
const val FORM_OK = 0
const val FORM_ERR_DIAMETER = 1
const val FORM_ERR_HANDLE = 2
const val FORM_ERR_RIBS = 3
const val FORM_ERR_NUMERIC = 4

// 物理量程（单位 cm）：蒲扇常规扇面径 1–60，柄长 0–60；扇骨数 1–32。
// 适用条件：超出量程的条目不参与面积与用料推算，只登记错误码。
const val DIAMETER_MIN = 1.0
const val DIAMETER_MAX = 60.0
const val HANDLE_MIN = 0.0
const val HANDLE_MAX = 60.0
const val RIBS_MIN = 1
const val RIBS_MAX = 32

// 单张蒲叶净有效覆盖面积（cm²）：包边需要叠压，实收面积取保守值，避免按满铺估叶导致缺料。
const val LEAF_AREA_CM2 = 120.0
// 蒲扇展开近似半圆盘，柄口处收拢不收整圆，故面积系数取 0.5。
const val HALF_DISK_FACTOR = 0.5
// 半圆质心到圆心的横向比例系数 4/(3π)，用于推算扇面重心相对柄口的偏移。
const val HALF_DISK_CENTER_RATIO = 4.0 / (3.0 * Math.PI)
// 扇面张角：蒲扇展开按半圆取 180°，弧长与骨距推算都以此张角为基准。
const val SECTOR_ANGLE_DEG = 180.0
// 蒲叶叠压余量一成五：净有效面积已在 LEAF_AREA_CM2 扣过，此处只存档便于复核用料。
const val LEAF_OVERLAP_RATIO = 0.15
// 大扇分界径：达到 24 cm 归大扇，用料与包边工序单独排。
const val BOUND_LARGE = 24.0
// 轻柄力臂上限：力臂不超过 15 cm 视为久握不累的轻柄。
const val LIGHT_ARM_MAX = 15.0

// 径合法性判定：先拦数值脏值，再判量程；返回对应状态码，供 Host 与预检复用。
fun diameterCode(v: Double): Int {
    if (!usableNumber(v)) return FORM_ERR_NUMERIC
    if (v < DIAMETER_MIN || v > DIAMETER_MAX) return FORM_ERR_DIAMETER
    return FORM_OK
}

// 柄长合法性判定：口径与径一致，脏值优先于越界。
fun handleCode(v: Double): Int {
    if (!usableNumber(v)) return FORM_ERR_NUMERIC
    if (v < HANDLE_MIN || v > HANDLE_MAX) return FORM_ERR_HANDLE
    return FORM_OK
}

// 扇骨数合法性判定：骨数为整数区间校验，非法回落骨数错误码。
fun ribsCode(v: Int): Int {
    if (v < RIBS_MIN || v > RIBS_MAX) return FORM_ERR_RIBS
    return FORM_OK
}

// 判定一个双精度值是否可参与运算：非 NaN 且非无穷。
// 为什么先筛数值：NaN 与 Inf 参与四则运算会把整条注记污染成无意义结果，且除零风险随之放大。
fun usableNumber(v: Double): Boolean {
    return !v.isNaN() && !v.isInfinite()
}

// 把状态码翻译成一句中文判读，供台账直接展示；未知码兜底为“未判读”。
fun formMessageOf(code: Int): String {
    return when (code) {
        FORM_OK -> "形制有效"
        FORM_ERR_DIAMETER -> "扇面径越界"
        FORM_ERR_HANDLE -> "柄长越界"
        FORM_ERR_RIBS -> "扇骨数非法"
        FORM_ERR_NUMERIC -> "入参含 NaN 或无穷"
        else -> "未判读"
    }
}

/**
 * 扇面形制注记模型。
 * 字段一律保留原始入参与推算结果；非法条目推算字段落零，便于统计时剔除而不丢档。
 */
data class PalmfanformModel(
    val diameter: Double,
    val handle: Double,
    val ribs: Int,
    val area: Double,
    val leafCount: Int,
    val arm: Double,
    val code: Int,
    val message: String
) {

    // 是否有效形制：状态码为 0 才算可进入用料与排序环节。
    fun isValid(): Boolean {
        return code == FORM_OK
    }

    // 扇骨单距（cm）：半圆弧长除以骨数；骨数合法且半径为正时才计算，否则回落 0 防除零。
    fun ribSpacing(): Double {
        if (!isValid() || ribs <= 0) return 0.0
        val radius = diameter / 2.0
        val arc = HALF_DISK_FACTOR * Math.PI * 2.0 * radius
        return arc / ribs
    }

    // 形制指纹：入参三元组拼串，供幂等比对与去重。
    fun fingerprint(): String {
        return "$diameter|$handle|$ribs"
    }

    // 半圆弧长：π·r；非法条目半径不可信，回落零避免带出脏几何量。
    fun arcLength(): Double {
        if (!isValid()) return 0.0
        return Math.PI * diameter / 2.0
    }

    // 单骨分摊面积：面积除以骨数；骨数非法回落零，守住除零。
    fun areaPerRib(): Double {
        if (!isValid() || ribs <= 0) return 0.0
        return area / ribs
    }

    // 是否大扇：径达到大扇分界径才成立；非法条目不计入大扇。
    fun isLargeFan(): Boolean {
        return isValid() && diameter >= BOUND_LARGE
    }

    // 是否轻柄：力臂不超轻柄上限；非法条目力臂为零，不参与轻柄判定。
    fun isLightHandle(): Boolean {
        return isValid() && arm <= LIGHT_ARM_MAX
    }

    // 一行摘要：合法条目回写径/骨/叶/力臂，非法条目回写错误说明，供台账列表展示。
    fun summary(): String {
        if (!isValid()) return message
        val armText = String.format("%.2f", arm)
        return "径 $diameter cm · 骨 $ribs · 叶 $leafCount 张 · 力臂 $armText cm"
    }
}
