package io.legado.app.core.chronicle.ganzhi

/**
 * 年表列举条目：一个公历年与其年干支；[year] 为整数（公元前为负），[ganzhi] 由换算内核正推。
 */
data class YearEntry(val year: Int, val ganzhi: Ganzhi)

/**
 * 区间干支列举：闭区间 [lower, upper] 逐年列干支，供年表 / 时间轴渲染。
 *
 * 有界输出：区间倒置、跨度超 [MAX_SPAN] 一律返空列表，不静默截断、不补造端点；跨度上限护住
 * 上层一次性枚举几万年后的内存与渲染成本。换算委托 [GanzhiConverter]，本件不另立锚点常量。
 */
class GanzhiRange(private val converter: GanzhiConverter = GanzhiConverter()) {

    /** 闭区间逐年列举；升序，年份与干支一一对应。非法区间返空列表。 */
    fun listIn(lower: Int, upper: Int): List<YearEntry> {
        if (lower > upper) return emptyList()
        if (upper - lower >= MAX_SPAN) return emptyList()
        return (lower..upper).map { YearEntry(it, converter.toGanzhi(it)) }
    }

    /** 区间内条目数；非法区间为 0，与 [listIn] 同口径。 */
    fun count(lower: Int, upper: Int): Int = listIn(lower, upper).size

    companion object {
        /** 单次枚举跨度上限（年）；超过先收窄区间，不批量铺开候选。 */
        const val MAX_SPAN: Int = 10000
    }
}
