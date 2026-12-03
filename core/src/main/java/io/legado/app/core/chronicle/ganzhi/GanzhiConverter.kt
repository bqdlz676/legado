package io.legado.app.core.chronicle.ganzhi

/**
 * 干支 ↔ 公历年换算内核。纯 JVM 算术：不读时钟、不联网、不引日期库、不读外部年表文件。
 *
 * ## 口径
 * - 锚点：公元 4 年为甲子年（与 `calendar/ganzhi_years.tsv` 同锚；4 与 1984 相差 1980 = 60×33，
 *   两锚等价）。换锚点只改 [ANCHOR_YEAR] 一处，正逆推同步生效。
 * - 年份编码：公元年用整数；公元前 N 年记为 -N（与年表负键同口径，如公元前 841 记作 -841），
 *   不设公元 0 年。取模在整数上进行，负余数先归一到非负再查表；正负年份同一套算法。
 * - 同一干支每 60 年一轮；[toYear] 在 `near - 30` 下界以上取距 near 最近的解，下界之外的上一轮
 *   不硬凑，顺延下一轮。
 */
class GanzhiConverter(anchorYear: Int = ANCHOR_YEAR) {

    private val anchorYear: Int = anchorYear

    /**
     * 公元年 → 年干支；正负数同算法。入参年份任意整数，不做越界拒否（取模本身封闭）。
     */
    fun toGanzhi(year: Int): Ganzhi {
        val diff = year - anchorYear
        val stem = Stem.of(euclidMod(diff, Stem.entries.size))!!
        val branch = Branch.of(euclidMod(diff, Branch.entries.size))!!
        return Ganzhi.pair(stem, branch)!!
    }

    /**
     * 干支 → 公历年：同干支候选相差 60，取距 [near] 最近、且不早于 `near - 30` 的解。
     *
     * 边界：早于下界的上一轮候选不纳入比较，避免把年代硬凑到参考年之前；等距（±30）时取较晚
     * 一年。返回值必为合法整数年；非法干支在构造层已拦，本件不再判空。
     */
    fun toYear(gz: Ganzhi, near: Int): Int {
        val first = anchorYear + gz.index
        val lower = near - HALF_CYCLE
        val d = lower - first
        // 最小的 k 使 first + 60k >= lower：d<=0 时整除向零取整恰为 ceil，d>0 向上取整。
        val k = if (d <= 0) d / CYCLE else (d + CYCLE - 1) / CYCLE
        val y = first + CYCLE * k
        // 只看前后三轮邻接候选；更远的一轮距 near 已超 60，不可能是最近解。
        val eligible = listOf(y - CYCLE, y, y + CYCLE).filter { it >= lower }
        // 先按距离升序，等距再按年份降序（取较晚一年）。
        return eligible.minWith(compareBy({ Math.abs(it - near) }, { -it }))
    }

    /** Euclidean 取模：结果恒落在 0..m-1，负数年差不归一到负序位。 */
    private fun euclidMod(a: Int, m: Int): Int = ((a % m) + m) % m

    companion object {
        /** 锚点公元年：公元 4 年甲子。 */
        const val ANCHOR_YEAR: Int = 4

        /** 六十甲子周期。 */
        const val CYCLE: Int = 60

        /** 反查窗口半周期：下界 = near - 30；上一轮候选早于此界即顺延。 */
        const val HALF_CYCLE: Int = 30
    }
}
