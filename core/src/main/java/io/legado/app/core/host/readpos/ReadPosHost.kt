package io.legado.app.core.host.readpos

import io.legado.app.core.host.readpos.PosEvent
import io.legado.app.core.host.readpos.PosMark
import io.legado.app.core.host.readpos.PosStage
import io.legado.app.core.host.readpos.PosState
import io.legado.app.core.host.readpos.ReadPosStats

/**
 * 阅读位置与翻页步进状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 章内页钳制、章末 / 章首挡回与非法跳页判定收口在本类，接线侧只能发事件不能就地改位置；
 * 适用条件：纯 JVM 调度层，不持有 UI / 平台类型，全程不做除零，跨章由上层决定）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - [PosState.pageInChapter] 恒钳在 [0, pageCount - 1]；越界步进被边界挡回，mark = [PosMark.CLAMPED]；
 * - [NextPage] 在章末只置 [atChapterEnd]，state 不变，不自动跨章（跨章由上层决定）；
 * - [PrevPage] 在章首只置 [atChapterStart]，state 不变；
 * - [SetChapter] 切章后章内页归 0；`pageCount == 0` 为非法空章进 Failed 并给 reason；
 *   `pageCount < 0` 视为页数缺失，退化按 1 处理并进 Degraded；全程不做除零；
 * - [JumpPage] 到非法页不动作，mark = [PosMark.INVALID]；
 * - 空态 / Failed 态下任何翻页与跳页均拒绝，不崩。
 */
class ReadPosHost {

    /** 当前位置快照（不可变，外部只读）。 */
    var pos: PosState = PosState(chapterIndex = -1, pageInChapter = -1, pageCount = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PosStage = PosStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PosMark = PosMark.PLAIN
        private set

    /** 最近一次 NextPage 是否被章末挡住。 */
    var atChapterEnd: Boolean = false
        private set

    /** 最近一次 PrevPage 是否被章首挡住。 */
    var atChapterStart: Boolean = false
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadPosStats = ReadPosStats.Empty
        private set

    /** 是否曾设过章节：空态靠这个标志判，不能看 pos.chapterIndex。 */
    private var hasChapter: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PosEvent): PosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        atChapterEnd = false
        atChapterStart = false
        return when (event) {
            is PosEvent.SetChapter -> onSetChapter(event.index, event.pageCount)
            PosEvent.NextPage -> onNextPage()
            PosEvent.PrevPage -> onPrevPage()
            is PosEvent.JumpPage -> onJumpPage(event.page)
            is PosEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onSetChapter(index: Int, pageCount: Int): PosState {
        if (index < 0) {
            stage = PosStage.Failed
            reason = "章节下标为负：$index"
            lastMark = PosMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return pos
        }
        if (pageCount == 0) {
            stage = PosStage.Failed
            reason = "章页数为 0，非法空章（除零风险已规避）"
            lastMark = PosMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return pos
        }
        if (pageCount < 0) {
            // 页数缺失：退化按 1 处理，不参与除零；章节位置仍可步进。
            pos = PosState(chapterIndex = index, pageInChapter = 0, pageCount = 1)
            stage = PosStage.Degraded
            reason = null
            lastMark = PosMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            hasChapter = true
            return pos
        }
        pos = PosState(chapterIndex = index, pageInChapter = 0, pageCount = pageCount)
        stage = PosStage.Ready
        reason = null
        lastMark = PosMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        hasChapter = true
        return pos
    }

    private fun onNextPage(): PosState {
        if (!hasChapter || stage == PosStage.Failed) {
            lastMark = PosMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return pos
        }
        val count = pos.pageCount.coerceAtLeast(1)
        if (pos.pageInChapter >= count - 1) {
            atChapterEnd = true
            lastMark = PosMark.CLAMPED
            stats = stats.copy(
                rejectedCount = stats.rejectedCount + 1,
                clampedCount = stats.clampedCount + 1,
            )
            return pos
        }
        pos = pos.copy(pageInChapter = pos.pageInChapter + 1)
        lastMark = PosMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return pos
    }

    private fun onPrevPage(): PosState {
        if (!hasChapter || stage == PosStage.Failed) {
            lastMark = PosMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return pos
        }
        if (pos.pageInChapter <= 0) {
            atChapterStart = true
            lastMark = PosMark.CLAMPED
            stats = stats.copy(
                rejectedCount = stats.rejectedCount + 1,
                clampedCount = stats.clampedCount + 1,
            )
            return pos
        }
        pos = pos.copy(pageInChapter = pos.pageInChapter - 1)
        lastMark = PosMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return pos
    }

    private fun onJumpPage(page: Int): PosState {
        if (!hasChapter || stage == PosStage.Failed) {
            lastMark = PosMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return pos
        }
        val count = pos.pageCount.coerceAtLeast(1)
        if (page < 0 || page >= count) {
            lastMark = PosMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return pos
        }
        if (page == pos.pageInChapter) {
            lastMark = PosMark.PLAIN
            return pos
        }
        pos = pos.copy(pageInChapter = page)
        lastMark = PosMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return pos
    }

    private fun onDataMissing(reason: String): PosState {
        this.reason = reason
        stage = if (hasChapter) PosStage.Failed else PosStage.Empty
        lastMark = PosMark.PLAIN
        return pos
    }
}
