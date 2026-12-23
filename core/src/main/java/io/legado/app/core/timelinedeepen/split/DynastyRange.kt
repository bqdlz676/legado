package io.legado.app.core.timelinedeepen.split

/**
 * 朝代年份区间（不可变纯数据；闭区间 [startYear, endYear]）。
 *
 * 为什么按年份数值判定：朝代归属只比年份整数大小，不靠朝代名字符串匹配、不靠年号
 * 换算；同名 / 异名朝代、年号更替都不影响归属判定，避免文案改动牵动切分口径。
 *
 * 〔口径〕
 * - [name] 只作文案回查与留痕，不参与年份比对。
 * - [startYear] > [endYear] 为自身倒置，属结构性坏数据，冲突检测归 [SplitEngine]。
 */
data class DynastyRange(
    /** 朝代注记名（如「春秋」「西汉」），只作文案。 */
    val name: String,
    /** 起始年（含）；公元前记负数。 */
    val startYear: Int,
    /** 结束年（含）。 */
    val endYear: Int,
) {

    /** 自身边界倒置：起始年晚于结束年。 */
    val isInverted: Boolean
        get() = startYear > endYear

    /**
     * 年份是否落在本朝代闭区间内（数值判定，含两端）。
     *
     * @param year 待判定公历年（带符号数值）
     */
    fun contains(year: Int): Boolean = year in startYear..endYear
}
