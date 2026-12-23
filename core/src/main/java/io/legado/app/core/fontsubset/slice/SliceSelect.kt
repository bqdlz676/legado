package io.legado.app.core.fontsubset.slice

/**
 * 按区间切子集：从码位表挑出落在给定区间内的码位（纯 JVM，确定性）。
 *
 * 〔规则〕
 *  - 空区间（倒置 / 非法 / [SliceRange.EMPTY] 哨兵）返回空集；不抛异常、不猜默认范围。
 *  - 输入码位表假定已去重升序；单区间输出保持升序，多区间并集去重后升序。
 */
object SliceSelect {

    /** 单区间切集；区间非法或码位表为空时返回空表。 */
    fun select(codepoints: List<Int>, range: SliceRange): List<Int> {
        if (!range.valid) return emptyList()
        return codepoints.filter { range.contains(it) }
    }

    /** 多区间切集：并集去重升序；空区间表返回空集（边界兜底，不留空指针路径）。 */
    fun selectMany(codepoints: List<Int>, ranges: List<SliceRange>): List<Int> {
        if (ranges.isEmpty()) return emptyList()
        val out = mutableSetOf<Int>()
        ranges.forEach { r ->
            codepoints.forEach { cp -> if (r.contains(cp)) out += cp }
        }
        return out.sorted()
    }
}
