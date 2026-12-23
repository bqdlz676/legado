package io.legado.app.core.campaign

/**
 * FU-120 在位起讫区间判定纯 JVM 内核：给定任期区间与事件年份，判定是否在位；
 * 端点开闭显式冻结，依据字段随区间留痕。
 *
 * 〔规则写死〕
 * - 出生年**不构成**在位开始：只有任期字段或即位年可作区间起点；生年不得反推为 start。
 * - 起点缺 → 判「无从判定」，reason 固定为「缺少任期起点」；终点缺同样无从判定。
 * - 终点默认开区间（EXCLUSIVE）：末年在位至该年年初，卒 / 退位当年不计入在位。
 * - 公元前年份按负数记（前 551 = -551），数值比较直接成立；本件不做「无公元 0 年」换算。
 *
 * 〔端点口径〕`start` / `end` 两端开闭必须由构造方显式传入；默认起点含、终点不含。
 * 两端口径混用（如起点不含、终点含）时按传入标记逐端判定，不在函数内隐式翻转。
 */

/** 区间端点开闭标记；取值只做显式留痕，判定逐端套用。 */
enum class Boundary {
    /** 端点含：事件年等于该端点年时计入。 */
    INCLUSIVE,

    /** 端点不含：事件年等于该端点年时不计入。 */
    EXCLUSIVE,
}

/**
 * 任期区间（不可变纯数据）。
 *
 * @param startYear 任期起年（带符号，公元前为负）；未知 null。生年不得填入此槽位。
 * @param endYear 任期讫年（带符号）；未知 null。
 * @param start 起点端点开闭，默认 [Boundary.INCLUSIVE]。
 * @param end 终点端点开闭，默认 [Boundary.EXCLUSIVE]。
 * @param basis 依据字段清单（如 ["reignStart", "reignEnd"]）；回源用，不参与判定计算。
 */
data class TenureInterval(
    val startYear: Int?,
    val endYear: Int?,
    val start: Boundary = Boundary.INCLUSIVE,
    val end: Boundary = Boundary.EXCLUSIVE,
    val basis: List<String> = emptyList(),
)

/**
 * 在位判定结论（不可变纯数据）。
 *
 * @param inTenure 是否在位；无从判定时恒 false。
 * @param reason 人可读原因，带年份与区间口径，供气泡 / 时间轴回源。
 */
data class TenureVerdict(
    val inTenure: Boolean,
    val reason: String,
)

/**
 * 判定事件年份是否落在任期区间内。
 *
 * @param year 事件年份（带符号，公元前为负）。
 * @param t 任期区间；起讫年份可缺，端点标记与依据字段见 [TenureInterval]。
 * @return [TenureVerdict]：是否在位 + 人可读原因；无从判定时 inTenure 恒 false。
 */
fun isInTenure(year: Int, t: TenureInterval): TenureVerdict {
    val startYear = t.startYear
    val endYear = t.endYear

    if (startYear == null) {
        return TenureVerdict(inTenure = false, reason = "缺少任期起点")
    }
    if (endYear == null) {
        return TenureVerdict(inTenure = false, reason = "缺少任期终点")
    }

    val afterStart = when (t.start) {
        Boundary.INCLUSIVE -> year >= startYear
        Boundary.EXCLUSIVE -> year > startYear
    }
    val beforeEnd = when (t.end) {
        Boundary.INCLUSIVE -> year <= endYear
        Boundary.EXCLUSIVE -> year < endYear
    }
    val inTenure = afterStart && beforeEnd

    val endpointText = when (t.end) {
        Boundary.INCLUSIVE -> "[$startYear, $endYear]"
        Boundary.EXCLUSIVE -> "[$startYear, $endYear)"
    }
    val reason = when {
        inTenure -> "事件 $year 落在任期 $endpointText 内"
        startYear == endYear ->
            "单年任期 $endpointText：起点终点同年，终点开区间下该年判不在位"
        else -> "事件 $year 不在任期 $endpointText 内"
    }
    return TenureVerdict(inTenure = inTenure, reason = reason)
}
