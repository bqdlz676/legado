package io.legado.app.core.host.tocfloat

import io.legado.app.core.host.tocfloat.FloatEntry
import io.legado.app.core.host.tocfloat.FloatMark
import io.legado.app.core.host.tocfloat.FloatStage
import io.legado.app.core.host.tocfloat.FloatState
import io.legado.app.core.host.tocfloat.TocfloatEvent
import io.legado.app.core.host.tocfloat.TocfloatStats

/**
 * 目录浮层状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，去重 / 兜底 /
 * 限额规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① entries 按 index 升序稳定排序，重复 index 保留先到者，计 deduped。
 * - ② Jump 越界或条目为空被拒，计 rejected。
 * - ③ centeredIndex 恒跟随 currentIndex。
 * - ④ title 空白用「第 N 章」兜底（N = index + 1），计 filled。
 * - ⑤ entries 超过 200 条只保留当前章前后各 100 条，计 trimmed。
 * - ⑥ 四态 Ready / Degraded（deduped / filled / trimmed）/ Empty（无条目）/ Failed。
 */
class TocfloatHost {

    private companion object {
        /** 条目数上限：超过则只留当前章窗口（判据⑤）。 */
        const val MAX_ENTRIES = 200

        /** 窗口半宽：当前章前后各保留 100 条（判据⑤）。 */
        const val WINDOW_HALF = 100
    }

    /** 当前浮层快照（不可变，外部只读）。 */
    var state: FloatState = FloatState(entries = emptyList(), currentIndex = -1, centeredIndex = -1)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FloatStage = FloatStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FloatMark = FloatMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocfloatStats = TocfloatStats.Empty
        private set

    /** 当前条目序列。 */
    private var entries: List<FloatEntry> = emptyList()

    /** 当前章节序号；-1 表示无条目（Empty 判据⑥）。 */
    private var currentIndex: Int = -1

    /** 居中章节序号；与 currentIndex 同源（判据③）。 */
    private var centeredIndex: Int = -1

    /** 降级置位：发生过 deduped / filled / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TocfloatEvent): FloatState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TocfloatEvent.DataReady -> onDataReady(event.list)
            is TocfloatEvent.Jump -> onJump(event.index)
            is TocfloatEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<FloatEntry>): FloatState {
        if (stage == FloatStage.Failed) {
            return reject()
        }
        if (raw.isEmpty()) {
            entries = emptyList()
            currentIndex = -1
            centeredIndex = -1
            lastMark = FloatMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            refreshStage()
            return publish()
        }

        val seen = mutableSetOf<Int>()
        val kept = mutableListOf<FloatEntry>()
        var deduped = 0
        for (entry in raw) {
            if (seen.contains(entry.index)) {
                deduped += 1
                continue
            }
            seen.add(entry.index)
            kept.add(entry)
        }

        val filled = mutableListOf<FloatEntry>()
        var filledCount = 0
        for (entry in kept) {
            val blank = entry.title.isBlank()
            val title = if (blank) {
                "第 ${entry.index + 1} 章"
            } else {
                entry.title
            }
            if (blank) {
                filledCount += 1
            }
            filled.add(FloatEntry(index = entry.index, title = title, anchored = entry.anchored))
        }

        val sorted = filled.sortedBy { it.index }
        if (currentIndex < 0 || sorted.none { it.index == currentIndex }) {
            currentIndex = sorted.first().index
        }
        centeredIndex = currentIndex

        var trimmed = 0
        var window = sorted
        if (sorted.size > MAX_ENTRIES) {
            val pos = sorted.indexOfFirst { it.index == currentIndex }
            val lo = (pos - WINDOW_HALF).coerceAtLeast(0)
            val hi = (pos + WINDOW_HALF).coerceAtMost(sorted.size - 1)
            window = sorted.subList(lo, hi + 1).toList()
            trimmed = sorted.size - window.size
        }
        entries = window

        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (filledCount > 0) {
            degraded = true
            stats = stats.copy(filledCount = stats.filledCount + filledCount)
        }
        if (trimmed > 0) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + trimmed)
        }
        lastMark = when {
            trimmed > 0 -> FloatMark.TRIMMED
            deduped > 0 -> FloatMark.DEDUPED
            filledCount > 0 -> FloatMark.FILLED
            else -> FloatMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onJump(index: Int): FloatState {
        if (stage == FloatStage.Failed) {
            return reject()
        }
        if (entries.isEmpty() || entries.none { it.index == index }) {
            return reject()
        }
        currentIndex = index
        centeredIndex = index
        lastMark = FloatMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FloatState {
        entries = emptyList()
        currentIndex = -1
        centeredIndex = -1
        degraded = false
        stage = FloatStage.Empty
        reason = null
        lastMark = FloatMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == FloatStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> FloatStage.Empty
            degraded -> FloatStage.Degraded
            else -> FloatStage.Ready
        }
    }

    private fun reject(): FloatState {
        lastMark = FloatMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): FloatState {
        state = FloatState(entries = entries, currentIndex = currentIndex, centeredIndex = centeredIndex)
        return state
    }
}
