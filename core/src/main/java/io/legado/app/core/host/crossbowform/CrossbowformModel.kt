package io.legado.app.core.host.crossbowform

// 状态码口径：0 为有效弩身形制；非零为各类越界、脏值或几何不闭合，Host 一律回模型而不抛异常。
// 为什么用状态码而不是异常：弩机工艺注记要先落台账再排产，越界条目必须保留原始入参与判读说明，不能在中途崩掉整批。
const val FORM_OK = 0
const val FORM_ERR_LIMB = 1
const val FORM_ERR_STRING = 2
const val FORM_ERR_FORCE = 3
const val FORM_ERR_NUMERIC = 4
const val FORM_ERR_GEOM = 5

// 物理量程（单位 cm / 斤）：弩臂单侧长 20–120，弓弦长 30–200，张弦力 5–300 斤。
// 适用条件：超出量程的条目不参与跨距、余量与射程推算，只登记错误码，留给后续复核。
const val LIMB_MIN = 20.0
const val LIMB_MAX = 120.0
const val STRING_MIN = 30.0
const val STRING_MAX = 200.0
const val FORCE_MIN = 5.0
const val FORCE_MAX = 300.0

// 理论有效射程折算系数：把“张弦力 × 拱高比”折算成弓步射程；取保守值，避免按满能量估射程导致失准。
// 为什么用拱高比：弩臂蓄能主要来自弓身张起的拱高，拱高相对臂长的比例决定势能释放效率，纯力量不代表射程。
const val RANGE_FACTOR = 1.6
// 上弦预紧余量下限（cm）：弦长比两臂合拢总长短出的部分须达到此值，上弦后梢口才吃紧不松脱。
const val MARGIN_MIN = 2.0
// 强弩分界力（斤）：达到此力归强弩档，射程与弦耗统计单独归集。
const val BOUND_STRONG_FORCE = 120.0

// 臂长合法性判定：先拦数值脏值，再判量程；返回对应状态码，供 Host 与预检复用。
fun limbCode(v: Double): Int {
    if (!usableNumber(v)) return FORM_ERR_NUMERIC
    if (v < LIMB_MIN || v > LIMB_MAX) return FORM_ERR_LIMB
    return FORM_OK
}

// 弦长合法性判定：口径与臂长一致，脏值优先于越界。
fun stringCode(v: Double): Int {
    if (!usableNumber(v)) return FORM_ERR_NUMERIC
    if (v < STRING_MIN || v > STRING_MAX) return FORM_ERR_STRING
    return FORM_OK
}

// 张弦力合法性判定：力为非负区间校验，脏值先拦。
fun forceCode(v: Double): Int {
    if (!usableNumber(v)) return FORM_ERR_NUMERIC
    if (v < FORCE_MIN || v > FORCE_MAX) return FORM_ERR_FORCE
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
        FORM_ERR_LIMB -> "弩臂长越界"
        FORM_ERR_STRING -> "弓弦长越界"
        FORM_ERR_FORCE -> "张弦力越界"
        FORM_ERR_NUMERIC -> "入参含 NaN 或无穷"
        FORM_ERR_GEOM -> "弓身三角不闭合"
        else -> "未判读"
    }
}

/**
 * 弩身形制注记模型。
 * 字段一律保留原始入参与推算结果；非法条目推算字段落零，便于统计时剔除而不丢档。
 */
data class CrossbowformModel(
    val limbLength: Double,
    val stringLength: Double,
    val drawForce: Double,
    val span: Double,
    val braceHeight: Double,
    val stringMargin: Double,
    val effectiveRange: Double,
    val code: Int,
    val message: String
) {

    // 是否有效形制：状态码为 0 才算可进入用料与排序环节。
    fun isValid(): Boolean {
        return code == FORM_OK
    }

    // 弓身三角是否闭合：弦长不超过两臂总长，梢口才系得住弦；不闭合归几何错误。
    fun geometryClosed(): Boolean {
        return isValid() && stringLength <= 2.0 * limbLength
    }

    // 上弦余量是否吃紧：余量达到下限才算预紧合格；余量不足的条目上弦后容易滑脱。
    fun marginAdequate(): Boolean {
        return isValid() && stringMargin >= MARGIN_MIN
    }

    // 单位张弦力折算射程（步每斤）：射程除以力；力合法为正才除，否则回落零守住除零。
    fun rangePerForce(): Double {
        if (!isValid() || drawForce <= 0.0) return 0.0
        return effectiveRange / drawForce
    }

    // 是否强弩：力达到强弩分界归强弩档；非法条目不计入强弩。
    fun isStrong(): Boolean {
        return isValid() && drawForce >= BOUND_STRONG_FORCE
    }

    // 形制指纹：入参三元组拼串，供幂等比对与去重。
    fun fingerprint(): String {
        return "$limbLength|$stringLength|$drawForce"
    }

    // 一行摘要：合法条目回写臂/弦/力/射程，非法条目回写错误说明，供台账列表展示。
    fun summary(): String {
        if (!isValid()) return message
        val rangeText = String.format("%.2f", effectiveRange)
        return "臂 ${limbLength} cm · 弦 ${stringLength} cm · 力 ${drawForce} 斤 · 射程 $rangeText 步"
    }
}
