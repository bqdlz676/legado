package io.legado.app.core.chronicle.ganzhi

/**
 * 建正口径：三代 / 先秦历法所建正月不同，同一月份在不同书里可能分属相邻两个干支年。
 * - [JIAN_YIN] 建寅（夏历，通行）：正月为寅月，岁首在孟春。
 * - [JIAN_CHOU] 建丑（殷历）：正月为丑月，岁首在季冬。
 * - [JIAN_ZI] 建子（周历）：正月为子月，岁首在仲冬（冬至所在月）。
 */
enum class Jianzheng(val label: String, val firstBranch: Branch) {
    JIAN_YIN("建寅", Branch.YIN),
    JIAN_CHOU("建丑", Branch.CHOU),
    JIAN_ZI("建子", Branch.ZI);
}

/**
 * 跨年修正结论。
 *
 * [yearDelta]：换算到通行建寅口径时年干支的进退年数（-1 退一年 / 0 同年；反向换算取相反数，
 * 修正幅度恒为 1 年）。[reason] 一句中文说明所据月份、建正与进退理由，供上层回源展示。
 */
data class JianzhengShift(val yearDelta: Int, val reason: String)

/**
 * 建正跨年修正器：把「某建正历法所记年月」对齐到通行建寅的年干支归属。纯算术，不排政权、
 * 不查年号在位区间。
 */
object JianzhengConverter {

    /**
     * 推算跨年修正。
     *
     * 为什么会有 ±1 年：年干支随正月换年；建子岁首比建寅早两个月、建丑早一个月。所记历法在
     * 正月之初的子 / 丑月，通行建寅尚属上年末，故所记年干支要退一年才落回建寅年份；正月对齐
     * 之后的月份同年。月份越界（非 1..12）不做修正，显式带回理由，不猜归属。
     *
     * @param gz 所记历法下的年干支（用于理由附记，不参与算术）。
     * @param jianzheng 所记历法建正。
     * @param month 月份序数 1..12，以所记历法正月为首。
     */
    fun shift(gz: Ganzhi, jianzheng: Jianzheng, month: Int): JianzhengShift {
        if (month !in 1..12) {
            return JianzhengShift(0, "月份 $month 越界（1..12），不做跨年修正")
        }
        val branchIdx = (jianzheng.firstBranch.ordinal + month - 1) % Branch.entries.size
        val monthBranch = Branch.of(branchIdx)!!
        val delta = when (jianzheng) {
            // 建子：正月子、二月丑，在建寅口径属上年十一、腊月，退一年；三月起对齐。
            Jianzheng.JIAN_ZI -> if (month <= 2) -1 else 0
            // 建丑：正月丑，在建寅口径属上年腊月，退一年；二月起对齐。
            Jianzheng.JIAN_CHOU -> if (month <= 1) -1 else 0
            // 建寅：岁首对齐，无修正。
            Jianzheng.JIAN_YIN -> 0
        }
        val reason = if (delta == 0) {
            "${jianzheng.label} ${month}月（${monthBranch.label}）与通行建寅岁首对齐，年干支「${gz.label}」同年"
        } else {
            "${jianzheng.label} ${month}月（${monthBranch.label}）属建寅上年末，年干支「${gz.label}」退一年归属"
        }
        return JianzhengShift(delta, reason)
    }

    /**
     * 直接给出修正后的年干支：退一年取上一甲子，其余原样返回。月份越界时原样返回，不猜。
     */
    fun correctedGanzhi(gz: Ganzhi, jianzheng: Jianzheng, month: Int): Ganzhi {
        val shift = shift(gz, jianzheng, month)
        return if (shift.yearDelta < 0) gz.prev() else gz
    }
}
