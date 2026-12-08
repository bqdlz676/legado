package io.legado.app.core.host.notifybadge

import io.legado.app.core.host.notifybadge.BadgeKind
import io.legado.app.core.host.notifybadge.BadgeState
import io.legado.app.core.host.notifybadge.NotifyBadgeEvent
import io.legado.app.core.host.notifybadge.NotifyBadgeMark
import io.legado.app.core.host.notifybadge.NotifyBadgeStage
import io.legado.app.core.host.notifybadge.NotifyBadgeStats

/**
 * 通知角标状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 计数钳到 [0, cap]，超 cap 存 cap、文案出「cap+」，计 capped（判据①）；
 * - count=0 且 kind=COUNT 时自动回落 NONE，计 autoNone（判据②）；
 * - 形态为 null（未知值）时回落 NONE，计 invalid（判据③）；
 * - [NotifyBadgeEvent.Clear] 只清 count 与 kind，visible 原样保留（判据④）；
 * - visible=false 时 SetXxx 照常改状态、不显示，不计拒绝（判据⑤）；
 * - 四态 Ready / Degraded(有 capped/autoNone/invalid) / Empty(未设置) / Failed（判据⑥）。
 *
 * 边界兜底：负计数按 0 收并走 invalid 支路；隐藏态不缓存丢失，恢复可见即最新内容。
 */
class NotifyBadgeHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: BadgeState = BadgeState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: NotifyBadgeStage = NotifyBadgeStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: NotifyBadgeMark = NotifyBadgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NotifyBadgeStats = NotifyBadgeStats.Empty
        private set

    private var kind: BadgeKind = BadgeKind.NONE
    private var count: Int = 0
    private var cap: Int = BadgeState.DEFAULT_CAP
    private var visible: Boolean = false
    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: NotifyBadgeEvent): BadgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = NotifyBadgeMark.PLAIN
        return when (event) {
            is NotifyBadgeEvent.SetCount -> onSetCount(event.n)
            is NotifyBadgeEvent.SetKind -> onSetKind(event.kind)
            NotifyBadgeEvent.Clear -> onClear()
            is NotifyBadgeEvent.SetVisible -> onSetVisible(event.on)
            NotifyBadgeEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): BadgeState {
        configured = true
        if (n < 0) {
            count = 0
            lastMark = NotifyBadgeMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (n > cap) {
            count = cap
            lastMark = NotifyBadgeMark.CAPPED
            stats = stats.copy(cappedCount = stats.cappedCount + 1)
        } else {
            count = n
            lastMark = NotifyBadgeMark.PLAIN
        }
        applyAutoNone()
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onSetKind(kind: BadgeKind?): BadgeState {
        configured = true
        if (kind == null) {
            this.kind = BadgeKind.NONE
            lastMark = NotifyBadgeMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else {
            this.kind = kind
            lastMark = NotifyBadgeMark.PLAIN
        }
        applyAutoNone()
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onClear(): BadgeState {
        count = 0
        kind = BadgeKind.NONE
        lastMark = NotifyBadgeMark.PLAIN
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onSetVisible(on: Boolean): BadgeState {
        visible = on
        lastMark = NotifyBadgeMark.PLAIN
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onReset(): BadgeState {
        kind = BadgeKind.NONE
        count = 0
        cap = BadgeState.DEFAULT_CAP
        visible = false
        configured = false
        reason = null
        stage = NotifyBadgeStage.Empty
        return snapshot()
    }

    /** 计数归零时 COUNT 形态自动回落 NONE，计 autoNone（判据②）。 */
    private fun applyAutoNone() {
        if (kind == BadgeKind.COUNT && count == 0) {
            kind = BadgeKind.NONE
            lastMark = NotifyBadgeMark.AUTO_NONE
            stats = stats.copy(autoNoneCount = stats.autoNoneCount + 1)
        }
    }

    private fun deriveStage(): NotifyBadgeStage {
        if (reason != null) {
            return NotifyBadgeStage.Failed
        }
        if (stats.cappedCount > 0 || stats.autoNoneCount > 0 || stats.invalidCount > 0) {
            return NotifyBadgeStage.Degraded
        }
        if (!configured) {
            return NotifyBadgeStage.Empty
        }
        return NotifyBadgeStage.Ready
    }

    private fun snapshot(): BadgeState {
        state = BadgeState(
            kind = kind,
            count = count,
            cap = cap,
            visible = visible,
        )
        return state
    }
}
