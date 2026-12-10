package io.legado.app.core.host.chapterbadge

import io.legado.app.core.host.chapterbadge.BadgeStateBadge
import io.legado.app.core.host.chapterbadge.ChapterbadgeEvent
import io.legado.app.core.host.chapterbadge.ChapterbadgeMark
import io.legado.app.core.host.chapterbadge.ChapterbadgeStage
import io.legado.app.core.host.chapterbadge.ChapterbadgeState
import io.legado.app.core.host.chapterbadge.ChapterbadgeStats

/**
 * 章节徽标状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，档位归一与
 * 汇总规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① status 只认 "已读" / "在读" / "未读"，其他回落 "未读"，计 invalid。
 * - ② annotated=true 优先显示 "批注" 徽记，计 annotated。
 * - ③ summary 取票数最多档位；平票按 "在读" > "已读" > "未读" 次序，计 tie。
 * - ④ index <0 丢弃，计 dropped。
 * - ⑤ 徽记超过 300 条只保留前 300 条，计 trimmed。
 * - ⑥ 四态 Ready / Degraded（有 invalid / annotated / tie / dropped / trimmed）/ Empty / Failed。
 */
class ChapterbadgeHost {

    private companion object {
        /** 徽记条数上限（判据⑤）。 */
        const val MAX_BADGES = 300

        /** 允许的状态档位（判据①）。 */
        val ALLOWED_STATUS = setOf("已读", "在读", "未读")

        /** 平票胜出次序：在读 > 已读 > 未读（判据③）。 */
        val TIE_ORDER = listOf("在读", "已读", "未读")
    }

    /** 当前徽标快照（不可变，外部只读）。 */
    var state: ChapterbadgeState = ChapterbadgeState(badges = emptyList(), summary = "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ChapterbadgeStage = ChapterbadgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChapterbadgeMark = ChapterbadgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapterbadgeStats = ChapterbadgeStats.Empty
        private set

    /** 当前归一徽记序列。 */
    private var badges: List<BadgeStateBadge> = emptyList()

    /** 当前汇总档位。 */
    private var summary: String = ""

    /** 降级置位：发生过 invalid / annotated / tie / dropped / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改徽记序列，归一与平票次序口径只此一处。 */
    fun dispatch(event: ChapterbadgeEvent): ChapterbadgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ChapterbadgeEvent.DataReady -> onDataReady(event.chapters)
            is ChapterbadgeEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawList: List<BadgeStateBadge>): ChapterbadgeState {
        if (stage == ChapterbadgeStage.Failed) {
            return reject()
        }
        if (rawList.isEmpty()) {
            badges = emptyList()
            summary = ""
            lastMark = ChapterbadgeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return publish()
        }

        val trimmed = if (rawList.size > MAX_BADGES) {
            rawList.size - MAX_BADGES
        } else {
            0
        }
        val capped = rawList.take(MAX_BADGES)

        var dropped = 0
        var invalid = 0
        var annotated = 0
        val retained = mutableListOf<BadgeStateBadge>()
        for (raw in capped) {
            if (raw.index < 0) {
                dropped += 1
                continue
            }
            val normalizedStatus = if (raw.status in ALLOWED_STATUS) {
                raw.status
            } else {
                invalid += 1
                "未读"
            }
            if (raw.annotated) {
                annotated += 1
            }
            retained.add(BadgeStateBadge(index = raw.index, status = normalizedStatus, annotated = raw.annotated))
        }

        badges = retained.toList()
        if (badges.isEmpty()) {
            summary = ""
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
            lastMark = ChapterbadgeMark.DROPPED
            refreshStage()
            return publish()
        }

        val counts = badges.groupingBy { it.status }.eachCount()
        val maxCount = counts.values.maxOrNull() ?: 0
        val tiedCount = counts.filterValues { it == maxCount }.size
        val tie = tiedCount > 1
        summary = TIE_ORDER.first { counts[it] == maxCount }

        if (invalid > 0) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
        }
        if (annotated > 0) {
            degraded = true
            stats = stats.copy(annotatedCount = stats.annotatedCount + annotated)
        }
        if (tie) {
            degraded = true
            stats = stats.copy(tieCount = stats.tieCount + 1)
        }
        if (dropped > 0) {
            degraded = true
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (trimmed > 0) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + trimmed)
        }
        lastMark = when {
            trimmed > 0 -> ChapterbadgeMark.TRIMMED
            dropped > 0 -> ChapterbadgeMark.DROPPED
            annotated > 0 -> ChapterbadgeMark.ANNOTATED
            tie -> ChapterbadgeMark.TIE
            invalid > 0 -> ChapterbadgeMark.INVALID
            else -> ChapterbadgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ChapterbadgeState {
        badges = emptyList()
        summary = ""
        degraded = false
        stage = ChapterbadgeStage.Empty
        reason = null
        lastMark = ChapterbadgeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ChapterbadgeStage.Failed) {
            return
        }
        stage = when {
            badges.isEmpty() -> ChapterbadgeStage.Empty
            degraded -> ChapterbadgeStage.Degraded
            else -> ChapterbadgeStage.Ready
        }
    }

    private fun reject(): ChapterbadgeState {
        lastMark = ChapterbadgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ChapterbadgeState {
        state = ChapterbadgeState(badges = badges, summary = summary)
        return state
    }
}
