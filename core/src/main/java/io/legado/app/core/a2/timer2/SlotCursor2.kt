package io.legado.app.core.a2.timer2

/**
 * 槽位游标辅助件：落位取模、游标推进、整轮回绕口径集中在此，时间轮件只做入轮与出轮。
 *
 * 为什么单拆：负数取模在 JVM 会回负号，槽位与游标的回绕在 place / tick / wrap
 * 三处重复出现；口径散点容易一处用 `%` 直取而在负延时上落负槽，故收口为纯函数。
 */
internal object SlotCursor2 {

    /** 默认兜底轮宽：入轮轮宽 ≤0 时夹回 16 槽。 */
    const val FALLBACK_SPAN: Int = 16

    /** 延时落位槽号：负数延时也回绕到 [0, span)，不出现负槽。 */
    fun slotOf(delay: Long, span: Int): Int =
        (((delay % span).toInt()) + span) % span

    /** 延时所在轮次：延时非负时为整除轮宽；负延时归调用方逾期分支，不进本函数。 */
    fun roundOf(delay: Long, span: Int): Long = delay / span

    /** 游标推进一格，到末槽后回绕到 0。 */
    fun step(current: Int, span: Int): Int = (current + 1) % span

    /** 判定推进后是否整轮回绕：下一槽回到 0 即跨过一轮。 */
    fun wrapped(previous: Int, next: Int): Boolean = next == 0 && previous != 0
}
