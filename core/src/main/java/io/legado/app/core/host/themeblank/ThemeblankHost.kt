package io.legado.app.core.host.themeblank

/**
 * 主题空态兜底状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，三种
 * 空态对应的文案键与兜底配色收口在本类，接线侧只能发事件不能就地改状态；适用
 * 条件：不取系统时钟、不依赖平台类型，时间一律走 nowMs 入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 主题为空：回查空态文案键与绢帛底色前景墨色兜底。
 * - ② 色值非法：回查非法态文案键与警戒暖色兜底。
 * - ③ 对比不足：回查低对比文案键与沉静蓝灰兜底。
 * - ④ 每次兜底记录成因、文案键与一对兜底配色。
 * - ⑤ 兜底配色均为合法打包 RGB，通道不越界。
 * - ⑥ 四态 Ready / Degraded（对比不足兜底）/ Empty（主题为空）/ Failed（色值非法）。
 */
class ThemeblankHost {

    private companion object {

        /** 主题为空兜底：墨色前景，绢帛底色。 */
        const val EMPTY_FG = 0x2A241C
        const val EMPTY_BG = 0xF2EAD8

        /** 色值非法兜底：绛红前景，浅红底。 */
        const val ILLEGAL_FG = 0x5A1A1A
        const val ILLEGAL_BG = 0xF7ECEC

        /** 对比不足兜底：深蓝前景，蓝灰底。 */
        const val LOW_CONTRAST_FG = 0x1F2A44
        const val LOW_CONTRAST_BG = 0xE8ECF4
    }

    /** 当前兜底快照（不可变，外部只读）。 */
    var state: BkState = BkState(entries = emptyList(), blanked = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BkStage = BkStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BkMark = BkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThemeblankStats = ThemeblankStats.Empty
        private set

    /** 已接受的兜底结果序列。 */
    private var entries: List<BkEntry> = emptyList()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BkEvent): BkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BkEvent.Blank -> onBlank(event.reason, event.nowMs)
            is BkEvent.Reset -> onReset()
        }
    }

    private fun onBlank(reason: BkReason, nowMs: Long): BkState {
        if (stage == BkStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        if (nowMs < 0L) {
            stage = BkStage.Failed
            this.reason = "nowMs 为负，时刻顺序非法"
            lastMark = BkMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }

        val (copyKey, fallbackFg, fallbackBg) = fallbackFor(reason)
        val entry = BkEntry(
            reason = reason,
            copyKey = copyKey,
            fallbackFg = fallbackFg,
            fallbackBg = fallbackBg,
        )
        entries = entries + entry
        lastMark = BkMark.PLAIN
        stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        stats = stats.copy(blankCount = stats.blankCount + 1)
        refreshStage(reason)
        return publish()
    }

    private fun onReset(): BkState {
        entries = emptyList()
        stage = BkStage.Empty
        reason = ""
        lastMark = BkMark.PLAIN
        return publish()
    }

    /** 按成因回查文案键与兜底配色，返回三元组（键，前景，背景）。 */
    private fun fallbackFor(reason: BkReason): Triple<String, Int, Int> {
        return when (reason) {
            BkReason.THEME_EMPTY -> Triple("theme.blank.empty", EMPTY_FG, EMPTY_BG)
            BkReason.ILLEGAL_COLOR -> Triple("theme.blank.illegal", ILLEGAL_FG, ILLEGAL_BG)
            BkReason.LOW_CONTRAST -> Triple("theme.blank.low_contrast", LOW_CONTRAST_FG, LOW_CONTRAST_BG)
        }
    }

    private fun refreshStage(reason: BkReason) {
        if (stage == BkStage.Failed) {
            return
        }
        stage = when (reason) {
            BkReason.THEME_EMPTY -> BkStage.Empty
            BkReason.ILLEGAL_COLOR -> BkStage.Failed
            BkReason.LOW_CONTRAST -> BkStage.Degraded
        }
    }

    private fun reject(message: String): BkState {
        reason = message
        lastMark = BkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage(BkReason.THEME_EMPTY)
        return publish()
    }

    private fun publish(): BkState {
        state = BkState(entries = entries, blanked = entries.size)
        return state
    }
}
