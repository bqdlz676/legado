package io.legado.app.core.fontsubset.slice

/**
 * 切片计划回执：汇总命中 / 排除 / 空区间留痕（纯 JVM 不可变）。
 *
 * 〔规则〕
 *  - 空区间表给出空集回执并置 [SlicePlan.valid] 为假；emptyRanges 登记未产出任何命中的区间下标，
 *    供上层排查区间配置，而不是静默吞掉。
 *  - 计划只做集合划分，不写字体文件、不做字形度量。
 */
object SlicePlanner {

    /**
     * 切片计划回执（不可变）。
     *
     * @property included 命中任一区间的码位，去重升序。
     * @property excluded 未命中任何区间的码位，升序。
     * @property rangeCount 入参区间个数。
     * @property emptyRanges 零命中区间在入参表中的下标，升序。
     * @property valid 区间表是否有效；空区间表为假，上层须先补区间配置。
     */
    data class SlicePlan(
        val included: List<Int>,
        val excluded: List<Int>,
        val rangeCount: Int,
        val emptyRanges: List<Int>,
        val valid: Boolean,
    ) {
        companion object {
            /** 空计划回执：区间表为空时的兜底，不伪造命中区间。 */
            val EMPTY: SlicePlan = SlicePlan(emptyList(), emptyList(), 0, emptyList(), valid = false)
        }
    }

    /** 对码位表按区间表出切片计划；included 与 excluded 互补且并集等于输入去重集。 */
    fun plan(codepoints: List<Int>, ranges: List<SliceRange>): SlicePlan {
        if (ranges.isEmpty()) return SlicePlan.EMPTY
        val included = mutableSetOf<Int>()
        val emptyRanges = mutableListOf<Int>()
        ranges.forEachIndexed { index, r ->
            val hit = codepoints.filter { r.contains(it) }
            if (hit.isEmpty()) emptyRanges += index else included += hit
        }
        val includedList = included.sorted()
        val excluded = codepoints.filterNot { it in included }.sorted()
        return SlicePlan(includedList, excluded, ranges.size, emptyRanges, valid = true)
    }
}
