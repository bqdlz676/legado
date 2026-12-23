package io.legado.app.core.fontsubset.slice

/**
 * 子集区间模型：闭区间 [start, end]，两端含端点（纯 JVM 不可变）。
 *
 * 〔规则〕
 *  - 区间按码位闭区间计；start > end 记 [reversed]，不参与命中判定，归一阶段由钳制件交换。
 *  - 区间只表达码位范围，不绑定字体；字体归属归 missfall 子包。
 */
data class SliceRange(
    val start: Int,
    val end: Int,
) {
    /** 边界是否写反（起点大于终点）；写反区间不命中任何码位。 */
    val reversed: Boolean get() = start > end

    /** 两端点是否都落在 Unicode 合法域内。 */
    val inDomain: Boolean get() = start in MIN..MAX && end in MIN..MAX

    /** 区间是否可用于命中判定：在域内且未写反。 */
    val valid: Boolean get() = inDomain && !reversed

    /** 码位是否落在本区间；非法区间一律不命中，不猜边界。 */
    fun contains(codepoint: Int): Boolean = valid && codepoint in start..end

    companion object {
        /** Unicode 合法码位下界（含本值）。 */
        const val MIN: Int = 0

        /** Unicode 合法码位上界（含本值，U+10FFFF）。 */
        const val MAX: Int = 0x10FFFF

        /** 空区间占位哨兵：切集时返回空集，不与任何码位命中。 */
        val EMPTY: SliceRange = SliceRange(1, 0)
    }
}
