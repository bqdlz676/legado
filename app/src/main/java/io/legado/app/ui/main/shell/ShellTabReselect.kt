package io.legado.app.ui.main.shell

/**
 * 底栏「重复点当前槽」判定（纯 JVM，无 Android 依赖，可单测）。
 *
 * 为什么需要：旧壳里双击底部书柜 tab 回顶是常用手势，迁到 Compose 三槽壳后
 * `InkShelfFragment.gotoTop()` 变成无人调用的孤儿——回顶能力静默消失。这里只做
 * 「这一次点击算不算双击的第二下」的纯判定，动作派发（滚回顶）留给宿主。
 *
 * 口径（为什么这么定）：
 *  - 只有「点的是当前已选中的槽」才可能是双击（点别的槽是切槽，不是重选）；
 *  - 只有书架槽有回顶语义（发现槽 / 设置槽没有可滚回顶的列表），其余槽不触发；
 *  - 时间窗 400ms：与系统双击判定同档，低于 250ms 手速不够、高于 600ms 会误伤连点切槽；
 *  - 首击只记账（[lastAt] 为 0 表示没有上一次），不触发动作。
 */
object ShellTabReselect {

    /** 双击判定窗口（ms）。 */
    const val WINDOW_MS: Long = 400L

    /**
     * 本次点击是否为「重选书架槽」的第二击。
     *
     * @param selected 点击前已选中的槽
     * @param clicked 本次点击的槽
     * @param lastAt 上一次点击已选书架槽的时刻（uptime 毫秒）；0 表示还没记过
     * @param now 本次点击时刻（uptime 毫秒）
     */
    fun isReselect(
        selected: ShellTab,
        clicked: ShellTab,
        lastAt: Long,
        now: Long,
    ): Boolean = clicked == ShellTab.BOOKSHELF &&
        selected == ShellTab.BOOKSHELF &&
        lastAt > 0L &&
        now >= lastAt &&
        now - lastAt <= WINDOW_MS

    /**
     * 按「点击历史」判重选（N-072）。
     *
     * 改判据：新判据 + 原因——旧判据要求 `selected == BOOKSHELF`，而 `selected` 是上一帧组合的入参：
     * 用户从发现槽点回书架、300ms 内再点一次（真人双击手速）时，第二次点击读到的 `selected` 可能仍是发现槽，
     * 于是「双击回顶」被静默吞掉；反之点击历史是同步记账的，不受重组时机影响。
     *
     * @param lastClicked 上一次点击的槽（null 表示本次是首次点击）
     * @param clicked 本次点击的槽
     * @param lastAt 上一次点击书架槽的时刻（uptime 毫秒）；0 表示还没记过
     * @param now 本次点击时刻（uptime 毫秒）
     */
    fun isReselectByClickHistory(
        lastClicked: ShellTab?,
        clicked: ShellTab,
        lastAt: Long,
        now: Long,
    ): Boolean = clicked == ShellTab.BOOKSHELF &&
        lastClicked == ShellTab.BOOKSHELF &&
        lastAt > 0L &&
        now >= lastAt &&
        now - lastAt <= WINDOW_MS
}
