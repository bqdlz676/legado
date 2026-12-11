package io.legado.app.core.robust

import java.time.Year

/**
 * 年份缺失兜底（N-006）。
 *
 * 为什么要有它：古籍与党史资料里年份经常缺、常写成 0、常出现负数（公元前写法混用）、
 * 也常因为数据录错出现 2099 这种未来年份。任何一处硬拼字符串都会让界面显示「0 年」「-221 年」，
 * 或者干脆显示空串让整行塌掉。这里统一成「年代未详」，宁可不说是哪年，也不能说错。
 *
 * 适用条件：纪年页、时间轴、人物生卒、战役年份、名物朝代等所有展示年份的地方。
 * 不适用：内部排序/计算的年份（那里需要真实数值，缺失就该由上层决定排哪）。
 */
object YearGap {

    /** 缺年时统一占位。用「未详」而不是「未知」：古籍语境里「未详」是行话，读者不会误读成网络错误。 */
    const val UNKNOWN_LABEL: String = "年代未详"

    /**
     * 年份 → 展示文案。
     *
     * @param year 原始年份，null 表示缺失
     * @param maxYear 合理上限，默认取当前年。为什么要上限：把 2099 当合法会把脏数据摊到界面上，
     *                而「未来年份」在史料里几乎只能是录错，宁可判未详。
     * @param withSuffix 是否带「年」字，默认带；时间轴刻度这类位置不需要后缀时传 false
     */
    fun label(year: Int?, maxYear: Int = Year.now().value, withSuffix: Boolean = true): String {
        if (year == null) return UNKNOWN_LABEL
        if (year <= 0) return UNKNOWN_LABEL // 0 与负数（公元前写法未统一）一律不猜，宁可未详
        if (year > maxYear) return UNKNOWN_LABEL
        return if (withSuffix) "$year 年" else year.toString()
    }

    /** 只要一个可判真假的结论时用这个：合法年份才算「有年」。 */
    fun isKnown(year: Int?, maxYear: Int = Year.now().value): Boolean =
        year != null && year in 1..maxYear

    /**
     * 区间展示：起讫任一缺失时不能显示「—1234 年」这种半截，
     * 缺失侧用「？」占位并保持整句可读。
     */
    fun rangeLabel(start: Int?, end: Int?, maxYear: Int = Year.now().value): String {
        val s = if (isKnown(start, maxYear)) start!!.toString() else "？"
        val e = if (isKnown(end, maxYear)) end!!.toString() else "？"
        if (s == "？" && e == "？") return UNKNOWN_LABEL
        return "$s—$e"
    }
}
