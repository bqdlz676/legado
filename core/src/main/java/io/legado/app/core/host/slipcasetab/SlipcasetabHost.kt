package io.legado.app.core.host.slipcasetab

/**
 * 扣手位宿主。
 * 为什么单独算：中心坐标、居中判定、指宽判定共用同一套套高口径，
 * 分开算会出现"中心算在中线外却判居中"或"指宽够仍判加宽"。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟。
 */
class SlipcasetabHost {

    fun resolve(input: SlipcasetabInput): SlipcasetabResult {
        if (input.tabTop < 0 || input.tabHeight < 0) {
            return SlipcasetabResult.Failed(CODE_ILLEGAL_TAB, KEY_ILLEGAL_TAB)
        }
        if (input.caseHeight < 0 || input.fingerWidth < 0) {
            return SlipcasetabResult.Failed(CODE_ILLEGAL_CASE, KEY_ILLEGAL_CASE)
        }
        if (input.caseHeight == 0) {
            return SlipcasetabResult.Empty(KEY_NO_CASE)
        }
        if (input.tabTop + input.tabHeight > input.caseHeight) {
            return SlipcasetabResult.Degraded(
                centerY = centerY(input.tabTop, input.tabHeight),
                reasonKey = KEY_OVERHANG
            )
        }
        val center = centerY(input.tabTop, input.tabHeight)
        val centered = isCentered(center, input.caseHeight)
        val enough = hasEnoughFinger(input.fingerWidth)
        return SlipcasetabResult.Ready(
            centerY = center,
            centered = centered,
            enoughFinger = enough,
            needWiden = !enough
        )
    }

    /** 扣手中心 y：上沿加半高；高度非法给 0。 */
    fun centerY(tabTop: Int, tabHeight: Int): Int {
        if (tabTop < 0 || tabHeight < 0) return 0
        return tabTop + tabHeight / 2
    }

    /** 是否居中：中心与套高中线偏差不超过容差；套高非法给 false。 */
    fun isCentered(centerY: Int, caseHeight: Int): Boolean {
        if (caseHeight <= 0) return false
        val mid = caseHeight / 2
        return absDiff(centerY, mid) <= CENTER_TOL
    }

    /** 指宽是否够：不小于指宽下限；负数给 false。 */
    fun hasEnoughFinger(fingerWidth: Int): Boolean {
        if (fingerWidth < 0) return false
        return fingerWidth >= FINGER_MIN
    }

    /** 两整数差的绝对值，避免引入数学库。 */
    fun absDiff(a: Int, b: Int): Int {
        val d = a - b
        return if (d < 0) -d else d
    }

    /** 距居中还差多少纵向单位；已居中或越界给 0。 */
    fun centerHeadroom(centerY: Int, caseHeight: Int): Int {
        if (caseHeight <= 0) return 0
        val mid = caseHeight / 2
        val diff = absDiff(centerY, mid)
        if (diff <= CENTER_TOL) return 0
        return diff - CENTER_TOL
    }

    companion object {
        const val CODE_ILLEGAL_TAB = 1
        const val CODE_ILLEGAL_CASE = 2

        const val KEY_ILLEGAL_TAB = "slipcase.tab.illegal_tab"
        const val KEY_ILLEGAL_CASE = "slipcase.tab.illegal_case"
        const val KEY_NO_CASE = "slipcase.tab.no_case"
        const val KEY_OVERHANG = "slipcase.tab.overhang"

        private const val CENTER_TOL = 2
        private const val FINGER_MIN = 20
    }
}
