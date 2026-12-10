package io.legado.app.core.a2.chronicle2

/** 干支组合：天干、地支、合写标签（如「甲子」）。 */
data class GanZhi(
    val stem: String,
    val branch: String,
    val label: String,
)

/** 年号段落：年号名、起止公元年；年号内纪年从 1 起。 */
data class ReignTitle(
    val name: String,
    val startYear: Long,
    val endYear: Long,
)

/** 纪年年份：year 为 null 即未知态，known 供上层分桶，不靠拆 null 字段。 */
data class EraYear(
    val year: Long?,
) {
    val known: Boolean get() = year != null
}

/**
 * 纪年换算：公元年与干支、年号互转。年份缺失走未知态返 null，不抛异常、不填 0 冒充。
 *
 * 为什么换算纯函数不接史料库：干支循环是确定算术；年号疆域与帝王世系属数据层，本层只做
 * 给定段落内的年份折算，避免内核硬编码史实表。
 */
object EraConverter {

    private val STEMS = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val BRANCHES = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

    /** 公元 4 年为甲子年，据此回推循环下标；入参 null 返 null（未知态）。 */
    fun ganZhi(year: Long?): GanZhi? {
        if (year == null) return null
        val stemIndex = (((year - 4) % 10 + 10) % 10).toInt()
        val branchIndex = (((year - 4) % 12 + 12) % 12).toInt()
        val stem = STEMS[stemIndex]
        val branch = BRANCHES[branchIndex]
        return GanZhi(stem, branch, stem + branch)
    }

    /**
     * 年号纪年折公元年：年号内第 [reignYear] 年 = 起始年 + 纪年 - 1。
     * 纪年 <1 或落在段落范围外返 null，不猜折算结果。
     */
    fun toGregorian(title: ReignTitle, reignYear: Long): Long? {
        if (reignYear < 1L) return null
        val year = title.startYear + reignYear - 1L
        return if (year in title.startYear..title.endYear) year else null
    }
}
