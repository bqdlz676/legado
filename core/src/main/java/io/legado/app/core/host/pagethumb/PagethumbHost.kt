package io.legado.app.core.host.pagethumb

import io.legado.app.core.host.pagethumb.PagethumbEvent
import io.legado.app.core.host.pagethumb.PagethumbStats
import io.legado.app.core.host.pagethumb.ThumbMark
import io.legado.app.core.host.pagethumb.ThumbRole
import io.legado.app.core.host.pagethumb.ThumbStage
import io.legado.app.core.host.pagethumb.ThumbState

/**
 * 页脊缩略状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，标记归一与页码校验规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① total < 1 视为无书，[PagethumbEvent.MoveTo] 被拒计 rejected。
 * - ② current 钳到 [1, total]，越界计 clamped。
 * - ③ marks 越界的页丢弃计 dropped；kind 非 BOOKMARK / NOTE 回落 BOOKMARK 计 invalid。
 * - ④ 同页多标记按 kind 保留先到者计 deduped。
 * - ⑤ marks 按 page 升序稳定排序。
 * - ⑥ 四态 Ready / Degraded（dropped / invalid / deduped / clamped）/ Empty（未设 total）/ Failed。
 */
class PagethumbHost {

    private companion object {
        /** 书签标记种类（判据③白名单）。 */
        const val KIND_BOOKMARK = "BOOKMARK"

        /** 笔记标记种类（判据③白名单）。 */
        const val KIND_NOTE = "NOTE"
    }

    /** 当前缩略快照（不可变，外部只读）。 */
    var state: ThumbState = ThumbState(total = 0, current = 1, marks = emptyList())
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ThumbStage = ThumbStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ThumbRole = ThumbRole.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PagethumbStats = PagethumbStats.Empty
        private set

    /** 当前总页数；0 表示无书（Empty 判据⑥）。 */
    private var total: Int = 0

    /** 当前页；无书时保留 1 作为默认位。 */
    private var current: Int = 1

    /** 当前标记序列。 */
    private var marks: List<ThumbMark> = emptyList()

    /** 降级置位：发生过 dropped / invalid / deduped / clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PagethumbEvent): ThumbState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PagethumbEvent.SetTotal -> onSetTotal(event.n)
            is PagethumbEvent.MoveTo -> onMoveTo(event.page)
            is PagethumbEvent.DataReady -> onDataReady(event.marks)
            is PagethumbEvent.Reset -> onReset()
        }
    }

    private fun onSetTotal(n: Int): ThumbState {
        if (stage == ThumbStage.Failed) {
            return reject()
        }
        if (n < 1) {
            total = 0
            current = 1
            marks = emptyList()
            lastMark = ThumbRole.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            refreshStage()
            return publish()
        }
        total = n
        val previous = current
        current = current.coerceIn(1, total)
        if (previous != current) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val kept = mutableListOf<ThumbMark>()
        var dropped = 0
        for (mark in marks) {
            if (mark.page in 1..total) {
                kept.add(mark)
            } else {
                dropped += 1
            }
        }
        marks = kept
        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        lastMark = if (previous != current) ThumbRole.CLAMPED else ThumbRole.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onMoveTo(page: Int): ThumbState {
        if (stage == ThumbStage.Failed) {
            return reject()
        }
        // 判据①：无书状态下翻页被拒。
        if (total < 1) {
            return reject()
        }
        val clamped = page < 1 || page > total
        current = page.coerceIn(1, total)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ThumbRole.CLAMPED
        } else {
            lastMark = ThumbRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(rawMarks: List<ThumbMark>): ThumbState {
        if (stage == ThumbStage.Failed) {
            return reject()
        }
        val kept = mutableListOf<ThumbMark>()
        val seen = mutableSetOf<Int>()
        var dropped = 0
        var invalid = 0
        var deduped = 0
        for (mark in rawMarks) {
            // 判据③：页越界（含无书）直接丢弃。
            if (total < 1 || mark.page < 1 || mark.page > total) {
                dropped += 1
                continue
            }
            val kind = if (mark.kind == KIND_BOOKMARK || mark.kind == KIND_NOTE) {
                mark.kind
            } else {
                invalid += 1
                KIND_BOOKMARK
            }
            // 判据④：同页重复保留先到者。
            if (seen.contains(mark.page)) {
                deduped += 1
                continue
            }
            seen.add(mark.page)
            kept.add(ThumbMark(page = mark.page, kind = kind))
        }
        // 判据⑤：按 page 升序稳定排序。
        marks = kept.sortedBy { it.page }
        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (invalid > 0) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        lastMark = when {
            dropped > 0 -> ThumbRole.DROPPED
            invalid > 0 -> ThumbRole.INVALID
            deduped > 0 -> ThumbRole.DEDUPED
            else -> ThumbRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ThumbState {
        total = 0
        current = 1
        marks = emptyList()
        degraded = false
        stage = ThumbStage.Empty
        reason = null
        lastMark = ThumbRole.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ThumbStage.Failed) {
            return
        }
        stage = when {
            total == 0 -> ThumbStage.Empty
            degraded -> ThumbStage.Degraded
            else -> ThumbStage.Ready
        }
    }

    private fun reject(): ThumbState {
        lastMark = ThumbRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ThumbState {
        state = ThumbState(total = total, current = current, marks = marks)
        return state
    }
}
