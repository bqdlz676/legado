package io.legado.app.core.host.bindgap

/**
 * 帖间缝隙宿主。
 * 为什么单独算：缝隙、加衬判定、衬条数必须共用同一个厚度与张力口径，
 * 分开算会出现"缝隙够大却不算衬"或"衬条比缝还厚"。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟。
 */
class BindgapHost {

    fun resolve(input: BindgapInput): BindgapResult {
        if (input.sigThickness < 0) {
            return BindgapResult.Failed(CODE_ILLEGAL_THICKNESS, KEY_ILLEGAL_THICKNESS)
        }
        if (input.tension < TENSION_MIN || input.tension > TENSION_MAX) {
            return BindgapResult.Failed(CODE_ILLEGAL_TENSION, KEY_ILLEGAL_TENSION)
        }
        if (input.sigThickness == 0) {
            return BindgapResult.Empty(KEY_NO_THICKNESS)
        }
        if (input.tension == TENSION_MAX) {
            return BindgapResult.Degraded(gap = 0, reasonKey = KEY_MAX_TENSION)
        }
        val gap = gapBetween(input.sigThickness, input.tension)
        val liner = needLiner(input.sigThickness, input.tension)
        val count = linerCount(input.sigThickness, input.tension)
        val relaxed = relaxedMilli(input.tension)
        return BindgapResult.Ready(
            gap = gap,
            needInsert = liner,
            insertCount = count,
            relaxedMilli = relaxed
        )
    }

    /** 缝隙：厚度按松弛千分比折减；非法入参给 0，除前判零。 */
    fun gapBetween(sigThickness: Int, tension: Int): Int {
        if (sigThickness <= 0) return 0
        if (tension < TENSION_MIN || tension > TENSION_MAX) return 0
        val relaxed = TENSION_MAX - tension
        return sigThickness * relaxed / TENSION_MAX
    }

    /** 松弛千分比：张力越低松弛越大；越界给 0。 */
    fun relaxedMilli(tension: Int): Int {
        if (tension < TENSION_MIN || tension > TENSION_MAX) return 0
        return TENSION_MAX - tension
    }

    /** 衬条单位厚：取帖厚四分之一，至少 1；厚度为零给 0。 */
    fun linerUnit(sigThickness: Int): Int {
        if (sigThickness <= 0) return 0
        val quarter = sigThickness / 4
        return if (quarter < 1) 1 else quarter
    }

    /** 是否加衬：缝隙达到帖厚四分之一（整数比较 gap*4 ≥ thickness）时加。 */
    fun needLiner(sigThickness: Int, tension: Int): Boolean {
        if (sigThickness <= 0) return false
        val gap = gapBetween(sigThickness, tension)
        // 交叉相乘：gap / thickness ≥ LINER_NUM / LINER_DEN（缝隙达到帖厚四分之一），
        // 分子常数乘缝隙侧、分母常数乘帖厚侧；两侧不可互换。
        return gap * LINER_DEN >= sigThickness * LINER_NUM
    }

    /** 衬条数：按衬条单位厚向上取整；不需加衬给 0，除前判零。 */
    fun linerCount(sigThickness: Int, tension: Int): Int {
        if (!needLiner(sigThickness, tension)) return 0
        val gap = gapBetween(sigThickness, tension)
        val unit = linerUnit(sigThickness)
        if (unit <= 0) return 0
        return (gap + unit - 1) / unit
    }

    /** 紧绷余量：距拉满还差多少千分比，供壳层提示线材负荷。 */
    fun tensionHeadroom(tension: Int): Int {
        if (tension < TENSION_MIN || tension > TENSION_MAX) return 0
        return TENSION_MAX - tension
    }

    companion object {
        const val CODE_ILLEGAL_THICKNESS = 1
        const val CODE_ILLEGAL_TENSION = 2

        const val KEY_ILLEGAL_THICKNESS = "bind.gap.illegal_thickness"
        const val KEY_ILLEGAL_TENSION = "bind.gap.illegal_tension"
        const val KEY_NO_THICKNESS = "bind.gap.no_thickness"
        const val KEY_MAX_TENSION = "bind.gap.max_tension"

        private const val TENSION_MIN = 0
        private const val TENSION_MAX = 1000
        private const val LINER_NUM = 1
        private const val LINER_DEN = 4
    }
}
