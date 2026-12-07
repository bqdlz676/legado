package io.legado.app.core.host.stringblank

// 兜底状态码口径：0 为正常入参；1–6 为六种已识别的兜底输入。
// 为什么六种都落确定对象：空态、断网、缺年份一类边界在工艺注记里必须有可落库的条目，
// 禁 null、禁抛异常，调用方拿到的永远是字段齐全的模型。
const val BLANK_OK = 0
const val BLANK_EMPTY_LIMB = 1
const val BLANK_ZERO_STRING = 2
const val BLANK_NEGATIVE_FORCE = 3
const val BLANK_ALL_NAN = 4
const val BLANK_OVERSIZE = 5
const val BLANK_UNDERSIZE = 6

// 量程（cm / 斤）：与形制包口径一致，用于极巨、极微两档的越界识别。
const val LIMB_MIN = 20.0
const val LIMB_MAX = 120.0
const val STRING_MIN = 30.0
const val STRING_MAX = 200.0
const val FORCE_MIN = 5.0
const val FORCE_MAX = 300.0

// 兜底折算系数：极巨条目按上限压回，极微条目按下限托底，射程估算统一用保守系数，避免外推。
const val FALLBACK_RANGE_FACTOR = 1.0

// 判定一个双精度值是否可参与运算：非 NaN 且非无穷。
// 为什么先筛数值：兜底分支要先认出全 NaN 与缺载臂，再谈量程越界。
fun usableNumber(v: Double): Boolean {
    return !v.isNaN() && !v.isInfinite()
}

// 六种兜底定名：按码号一一对应，供台账旁注直接展示。
fun caseNameOf(code: Int): String {
    return when (code) {
        BLANK_OK -> "入参正常"
        BLANK_EMPTY_LIMB -> "空弩臂"
        BLANK_ZERO_STRING -> "零弓弦长"
        BLANK_NEGATIVE_FORCE -> "负张弦力"
        BLANK_ALL_NAN -> "参数全 NaN"
        BLANK_OVERSIZE -> "极巨超上限"
        BLANK_UNDERSIZE -> "极微低于下限"
        else -> "未识别兜底"
    }
}

// 把兜底码翻译成一句中文判读；未知码兜底为“未识别兜底”。
fun blankMessageOf(code: Int): String {
    return when (code) {
        BLANK_OK -> "可参与推算"
        BLANK_EMPTY_LIMB -> "弩臂缺载，已按空臂兜底"
        BLANK_ZERO_STRING -> "弦长为零，已按空弦兜底"
        BLANK_NEGATIVE_FORCE -> "力值反向，已按零力兜底"
        BLANK_ALL_NAN -> "三项全脏，已按空态兜底"
        BLANK_OVERSIZE -> "数值极巨，已压回上限"
        BLANK_UNDERSIZE -> "数值极微，已托底下限"
        else -> "未判读"
    }
}

/**
 * 六种兜底注记模型：任何非法入参都落成字段齐全的确定对象。
 * 推算字段在兜底条目里回落保守值，不返 null、不带 NaN，便于统计与落库。
 */
data class StringblankModel(
    val limb: Double,
    val string: Double,
    val force: Double,
    val fallbackSpan: Double,
    val fallbackMargin: Double,
    val fallbackRange: Double,
    val code: Int,
    val caseName: String,
    val recovered: Boolean
) {

    // 是否兜底条目：非零码即落入六种兜底之一。
    fun isFallback(): Boolean {
        return code != BLANK_OK
    }

    // 是否确定对象：本模型一经构造字段齐全，恒为真；供调用方断言不出现 null 态。
    fun isDeterministic(): Boolean {
        return true
    }

    // 兜底指纹：入参三元组与码号拼串，供幂等比对与重复兜底去重。
    fun fingerprint(): String {
        return "$limb|$string|$force|$code"
    }

    // 一行摘要：正常条目回写三件入参，兜底条目回写情形与处置说明，供台账列表展示。
    fun summary(): String {
        if (!isFallback()) return "臂 $limb · 弦 $string · 力 $force"
        return "$caseName：${blankMessageOf(code)}"
    }

    // 回落射程是否可用：非负且有限才算可带出估算；脏态条目射程必为保守零值。
    fun fallbackUsable(): Boolean {
        return fallbackRange.isFinite() && fallbackRange >= 0.0
    }

    // 回落跨距是否吃紧：跨距达到弦长下限才算上弦余量合格；兜底条目按夹回值判。
    fun fallbackSpanAdequate(): Boolean {
        return fallbackSpan >= STRING_MIN
    }
}
