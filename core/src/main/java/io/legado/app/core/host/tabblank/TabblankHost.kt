package io.legado.app.core.host.tabblank

/**
 * 页签空态判定状态机迁移器（纯 JVM 纯数据，可单测，不碰文案框架）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 页签为 0：copyKey = tab.blank.none，suggestion = tab.blank.none.hint，stage 落 Empty。
 * - ② 全部隐藏（hiddenCount == count 且 count > 0）：copyKey = tab.blank.all_hidden，
 *   suggestion = tab.blank.all_hidden.hint，stage 落 Empty。
 * - ③ 页高过小（pageHeight < [MIN_HEIGHT] 36）：copyKey = tab.blank.too_short，
 *   suggestion = tab.blank.too_short.hint，stage 落 Degraded。
 * - ④ 判定优先级：无页签 → 全部隐藏 → 页高过小 → 常规可展示；互不抢态。
 * - ⑤ count 越界、hiddenCount > count、页高为负进 Failed，不产生非法文案。
 * - ⑥ 四态 Ready / Degraded（页高过小）/ Empty（无页签或全隐藏）/ Failed（携带 reason，空串表正常）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class TabblankHost {

    private companion object {
        const val MIN_HEIGHT = 36
        const val MAX_COUNT = 1000
        const val MAX_HEIGHT = 100000
    }

    /** 当前判定快照（不可变，外部只读）。 */
    var state: TabblankState = TabblankState(
        count = 0,
        pageHeight = 0,
        hiddenCount = 0,
        presentation = TabblankPresentation(copyKey = "", suggestion = ""),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TabblankStage = TabblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TabblankMark = TabblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TabblankStats = TabblankStats.Empty
        private set

    private var everInspected: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TabblankEvent): TabblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TabblankEvent.Inspect -> onInspect(event.count, event.pageHeight, event.hiddenCount)
            is TabblankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(count: Int, pageHeight: Int, hiddenCount: Int): TabblankState {
        if (stage is TabblankStage.Failed) {
            reject()
            return state
        }
        if (count < 0 || count > MAX_COUNT) {
            fail("页签数量越界：count=$count")
            return state
        }
        if (pageHeight < 0 || pageHeight > MAX_HEIGHT) {
            fail("页高非法：pageHeight=$pageHeight")
            return state
        }
        if (hiddenCount < 0 || hiddenCount > count) {
            fail("隐藏数越界：hidden=$hiddenCount, count=$count")
            return state
        }
        everInspected = true
        degraded = false
        when {
            count == 0 -> {
                state = TabblankState(
                    count = count,
                    pageHeight = pageHeight,
                    hiddenCount = hiddenCount,
                    presentation = TabblankPresentation(
                        copyKey = "tab.blank.none",
                        suggestion = "tab.blank.none.hint",
                    ),
                )
                stage = TabblankStage.Empty
                lastMark = TabblankMark.NONE
                stats = stats.copy(noneCount = stats.noneCount + 1)
            }
            hiddenCount == count -> {
                state = TabblankState(
                    count = count,
                    pageHeight = pageHeight,
                    hiddenCount = hiddenCount,
                    presentation = TabblankPresentation(
                        copyKey = "tab.blank.all_hidden",
                        suggestion = "tab.blank.all_hidden.hint",
                    ),
                )
                stage = TabblankStage.Empty
                lastMark = TabblankMark.ALL_HIDDEN
                stats = stats.copy(allHiddenCount = stats.allHiddenCount + 1)
            }
            pageHeight < MIN_HEIGHT -> {
                state = TabblankState(
                    count = count,
                    pageHeight = pageHeight,
                    hiddenCount = hiddenCount,
                    presentation = TabblankPresentation(
                        copyKey = "tab.blank.too_short",
                        suggestion = "tab.blank.too_short.hint",
                    ),
                )
                stage = TabblankStage.Degraded
                degraded = true
                lastMark = TabblankMark.TOO_SHORT
                stats = stats.copy(tooShortCount = stats.tooShortCount + 1)
            }
            else -> {
                state = TabblankState(
                    count = count,
                    pageHeight = pageHeight,
                    hiddenCount = hiddenCount,
                    presentation = TabblankPresentation(copyKey = "", suggestion = ""),
                )
                stage = TabblankStage.Ready
                lastMark = TabblankMark.PLAIN
                stats = stats.copy(readyCount = stats.readyCount + 1)
            }
        }
        return state
    }

    private fun onReset(): TabblankState {
        everInspected = false
        degraded = false
        reason = ""
        lastMark = TabblankMark.PLAIN
        state = TabblankState(
            count = 0,
            pageHeight = 0,
            hiddenCount = 0,
            presentation = TabblankPresentation(copyKey = "", suggestion = ""),
        )
        stage = TabblankStage.Empty
        return state
    }

    private fun reject() {
        lastMark = TabblankMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = TabblankStage.Failed
        lastMark = TabblankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
