package io.legado.app.ui2.reader.turn

/**
 * 翻页合法性守卫：在调度之前先挡掉越界 / 原地 / 空目录的请求，
 * 与 [TurnScheduler] 分开——守卫只判能不能翻，调度才定怎么翻。
 */
class TurnGuard {

    /**
     * 能否从 [current] 翻到 [to]。
     *
     * 否定条件任一成立即 false：目录为空（[total] ≤0）；当前页不在 [0,total)；
     * 目标页不在 [0,total)；目标与当前同页（原地翻不构成翻页）。
     */
    fun canTurn(total: Int, current: Int, to: Int): Boolean {
        if (total <= 0) return false
        if (current < 0 || current >= total) return false
        if (to < 0 || to >= total) return false
        return to != current
    }

    /** 两页是否同页；页号相等即同页，不依赖目录长度。 */
    fun isSamePage(a: Int, b: Int): Boolean = a == b
}
