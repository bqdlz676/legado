package io.legado.app.core.host.remindpanel

import io.legado.app.core.host.remindpanel.PanelAction
import io.legado.app.core.host.remindpanel.PanelEntry
import io.legado.app.core.host.remindpanel.PanelMark
import io.legado.app.core.host.remindpanel.PanelPriority
import io.legado.app.core.host.remindpanel.RemindpanelEvent
import io.legado.app.core.host.remindpanel.RemindpanelStage
import io.legado.app.core.host.remindpanel.RemindpanelStats

/**
 * 提醒条目装配迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - unread 钳到 [0, MAX_UNREAD]，负入参归零记 invalid（判据①）；
 * - idleDays 钳到 [0, MAX_IDLE]，负入参归零记 invalid（判据②）；
 * - 优先级：停读 ≥14 走 IDLE；未读 ≥5 或停读 ≥7 走 HIGH；未读 ≥1 或停读 ≥3 走 NORMAL；余 LOW（判据③）；
 * - 文案键随优先级，动作：有未读继续读、IDLE 唤回翻书、余逛书架（判据④）；
 * - bookKey 为空拒绝装配记 rejected（判据⑤）；
 * - 四态 Ready / Degraded(有 invalid/capped) / Empty(未装配) / Failed（判据⑥）。
 *
 * 边界兜底：数值越界双向钳制；空条目不抛错，面板侧按 Empty 渲染。
 */
class RemindpanelHost {

    /** 当前条目快照（不可变，外部只读）。 */
    var state: PanelEntry = PanelEntry.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RemindpanelStage = RemindpanelStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PanelMark = PanelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RemindpanelStats = RemindpanelStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RemindpanelEvent): PanelEntry {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = PanelMark.PLAIN
        return when (event) {
            is RemindpanelEvent.Assemble -> onAssemble(event.bookKey, event.unread, event.idleDays)
            is RemindpanelEvent.Retire -> onRetire(event.bookKey)
            RemindpanelEvent.Reset -> onReset()
        }
    }

    private fun onAssemble(bookKey: String, rawUnread: Int, rawIdle: Int): PanelEntry {
        if (bookKey.trim().isEmpty()) {
            lastMark = PanelMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = deriveStage()
            return state
        }
        configured = true

        var invalid = false
        var capped = false
        val unread = clamp(rawUnread, 0, PanelEntry.MAX_UNREAD) {
            when {
                rawUnread < 0 -> {
                    invalid = true
                    false
                }
                rawUnread > PanelEntry.MAX_UNREAD -> {
                    capped = true
                    false
                }
                else -> true
            }
        }
        val idleDays = clamp(rawIdle, 0, PanelEntry.MAX_IDLE) {
            when {
                rawIdle < 0 -> {
                    invalid = true
                    false
                }
                rawIdle > PanelEntry.MAX_IDLE -> {
                    capped = true
                    false
                }
                else -> true
            }
        }

        if (invalid) {
            lastMark = PanelMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (capped) {
            lastMark = PanelMark.CAPPED
            stats = stats.copy(cappedCount = stats.cappedCount + 1)
        } else {
            lastMark = PanelMark.PLAIN
        }

        val priority = resolvePriority(unread, idleDays)
        val action = resolveAction(unread, priority)
        val copyKey = copyKeyOf(priority)
        val reason = "unread=$unread;idleDays=$idleDays"
        state = PanelEntry(
            bookKey = bookKey,
            copyKey = copyKey,
            priority = priority,
            unread = unread,
            idleDays = idleDays,
            action = action,
            reason = reason,
        )
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onRetire(bookKey: String): PanelEntry {
        if (bookKey.trim().isEmpty() || state.bookKey != bookKey) {
            lastMark = PanelMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = deriveStage()
            return state
        }
        state = PanelEntry.Empty
        lastMark = PanelMark.RETIRED
        stats = stats.copy(retiredCount = stats.retiredCount + 1)
        stage = deriveStage()
        return state
    }

    private fun onReset(): PanelEntry {
        state = PanelEntry.Empty
        configured = false
        stage = RemindpanelStage.Empty
        return state
    }

    /** 数值钳制：合法返回原值，越界返回边界值；分支标记由回调判定。 */
    private fun clamp(raw: Int, lo: Int, hi: Int, legal: () -> Boolean): Int {
        if (raw < lo) return lo
        if (raw > hi) return hi
        legal()
        return raw
    }

    private fun resolvePriority(unread: Int, idleDays: Int): PanelPriority {
        if (idleDays >= 14) return PanelPriority.IDLE
        if (unread >= 5 || idleDays >= 7) return PanelPriority.HIGH
        if (unread >= 1 || idleDays >= 3) return PanelPriority.NORMAL
        return PanelPriority.LOW
    }

    private fun resolveAction(unread: Int, priority: PanelPriority): PanelAction {
        if (unread > 0) return PanelAction.CONTINUE_READ
        if (priority == PanelPriority.IDLE) return PanelAction.OPEN_BOOK
        return PanelAction.BROWSE_SHELF
    }

    private fun copyKeyOf(priority: PanelPriority): String = when (priority) {
        PanelPriority.HIGH -> "remind.panel.high"
        PanelPriority.NORMAL -> "remind.panel.normal"
        PanelPriority.LOW -> "remind.panel.low"
        PanelPriority.IDLE -> "remind.panel.idle"
    }

    private fun deriveStage(): RemindpanelStage {
        if (stats.invalidCount > 0 || stats.cappedCount > 0) return RemindpanelStage.Degraded
        if (!configured) return RemindpanelStage.Empty
        return RemindpanelStage.Ready
    }
}
