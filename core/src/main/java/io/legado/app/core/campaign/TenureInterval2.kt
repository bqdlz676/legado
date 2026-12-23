package io.legado.app.core.campaign

/**
 * FU-120 在位起讫区间判定纯 JVM 内核（对照组 2 号件）：给定任期区间与事件年份，
 * 判定是否在位；端点开闭显式冻结，依据字段随区间留痕。
 *
 * 〔对照组说明〕同域既有 disambiguate 包只在打分时内联比较生卒区间，chronicle 包
 * 做年号在位标注；本件是独立的区间判定纯函数，端点枚举、依据字段、无从判定分支
 * 自成闭环，与既有件并存对照，互不改写。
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
object TenureIntervalJudge2 {

    /**
     * 判定事件年份是否落在任期区间内（2 号对照形）。
     *
     * @param year 事件年份（带符号，公元前为负）。
     * @param t 任期区间；起讫年份可缺，端点标记与依据字段见 [TenureInterval2]。
     * @return [TenureVerdict2]：是否在位 + 人可读原因；无从判定时 inTenure 恒 false。
     */
    fun isInTenure2(year: Int, t: TenureInterval2): TenureVerdict2 {
        val startYear = t.startYear
        val endYear = t.endYear

        if (startYear == null) {
            return TenureVerdict2(inTenure = false, reason = "缺少任期起点")
        }
        if (endYear == null) {
            return TenureVerdict2(inTenure = false, reason = "缺少任期终点")
        }

        val afterStart = when (t.start) {
            Boundary2.INCLUSIVE -> year >= startYear
            Boundary2.EXCLUSIVE -> year > startYear
        }
        val beforeEnd = when (t.end) {
            Boundary2.INCLUSIVE -> year <= endYear
            Boundary2.EXCLUSIVE -> year < endYear
        }
        val inTenure = afterStart && beforeEnd

        val endpointText = when (t.end) {
            Boundary2.INCLUSIVE -> "[$startYear, $endYear]"
            Boundary2.EXCLUSIVE -> "[$startYear, $endYear)"
        }
        val reason = when {
            inTenure -> "事件 $year 落在任期 $endpointText 内"
            startYear == endYear ->
                "单年任期 $endpointText：起点终点同年，终点开区间下该年判不在位"
            else -> "事件 $year 不在任期 $endpointText 内"
        }
        return TenureVerdict2(inTenure = inTenure, reason = reason)
    }
}

/** 区间端点开闭标记；取值只做显式留痕，判定逐端套用。 */
enum class Boundary2 {
    /** 端点含：事件年等于该端点年时计入。 */
    INCLUSIVE,

    /** 端点不含：事件年等于该端点年时不计入。 */
    EXCLUSIVE,
}

/**
 * 任期区间（不可变纯数据，2 号对照形）。
 *
 * @param startYear 任期起年（带符号，公元前为负）；未知 null。生年不得填入此槽位。
 * @param endYear 任期讫年（带符号）；未知 null。
 * @param start 起点端点开闭，默认 [Boundary2.INCLUSIVE]。
 * @param end 终点端点开闭，默认 [Boundary2.EXCLUSIVE]。
 * @param basis 依据字段清单（如 ["reignStart", "reignEnd"]）；回源用，不参与判定计算。
 */
data class TenureInterval2(
    val startYear: Int?,
    val endYear: Int?,
    val start: Boundary2 = Boundary2.INCLUSIVE,
    val end: Boundary2 = Boundary2.EXCLUSIVE,
    val basis: List<String> = emptyList(),
)

/**
 * 在位判定结论（不可变纯数据，2 号对照形）。
 *
 * @param inTenure 是否在位；无从判定时恒 false。
 * @param reason 人可读原因，带年份与区间口径，供气泡 / 时间轴回源。
 */
data class TenureVerdict2(
    val inTenure: Boolean,
    val reason: String,
)
