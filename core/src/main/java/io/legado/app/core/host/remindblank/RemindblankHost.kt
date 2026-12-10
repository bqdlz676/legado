package io.legado.app.core.host.remindblank

import io.legado.app.core.host.remindblank.BlankAction
import io.legado.app.core.host.remindblank.BlankKind
import io.legado.app.core.host.remindblank.BlankMark
import io.legado.app.core.host.remindblank.BlankState
import io.legado.app.core.host.remindblank.RemindblankEvent
import io.legado.app.core.host.remindblank.RemindblankStage
import io.legado.app.core.host.remindblank.RemindblankStats

/**
 * 空态判定迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 未读数钳到 [0, MAX_UNREAD]，负入参归零记 invalid（判据①）；
 * - 文案键随空态情形一一对应（判据②）；
 * - 动作：权限缺失去设置、已读去推荐、无提醒逛书架（判据③）；
 * - 裁决优先级：权限缺失 > 全部已读 > 无提醒 > 无空态（判据④）；
 * - 已读标记与未读数矛盾时作废已读标记，记 invalid（判据⑤）；
 * - 四态 Ready / Degraded(invalid 或权限缺失) / Empty(无空态) / Failed（判据⑥）。
 *
 * 边界兜底：布尔入参按 false 收；矛盾输入不抛错，降级为常规判定。
 *
 * 收口取舍：裁决优先级固定为权限 > 已读 > 无提醒 > 无空态，多重命中归属唯一可对账；未读数闭区间 [0, MAX_UNREAD]，等号原样接受、越界才钳，负值归零并记 invalid 留痕；已读标记与未读数矛盾时作废已读标记而不是丢弃整事件，矛盾以 invalid 留痕；布尔入参按 false 收，矛盾输入不抛错、降级为常规判定。
 */
class RemindblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RemindblankStage = RemindblankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RemindblankStats = RemindblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RemindblankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = BlankMark.PLAIN
        return when (event) {
            is RemindblankEvent.Assess -> onAssess(event)
            RemindblankEvent.Reset -> onReset()
        }
    }

    private fun onAssess(event: RemindblankEvent.Assess): BlankState {
        configured = true
        var invalid = false

        var unread = event.unread
        if (unread < 0) {
            invalid = true
            unread = 0
        } else if (unread > BlankState.MAX_UNREAD) {
            unread = BlankState.MAX_UNREAD
        }

        var allReadFlag = event.allRead
        if (allReadFlag && unread > 0) {
            invalid = true
            allReadFlag = false
        }

        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }

        val kind = resolveKind(event.permGranted, allReadFlag, event.noReminder)
        val copyKey = copyKeyOf(kind)
        val action = actionOf(kind)
        val detail = "unread=$unread"

        if (kind == BlankKind.PERMISSION_MISSING) {
            stats = stats.copy(permissionCount = stats.permissionCount + 1)
        }
        if (kind == BlankKind.NONE) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
        }

        lastMark = when {
            kind == BlankKind.PERMISSION_MISSING -> BlankMark.PERMISSION
            kind == BlankKind.NONE -> BlankMark.EMPTY
            invalid -> BlankMark.INVALID
            else -> BlankMark.PLAIN
        }
        state = BlankState(
            kind = kind,
            copyKey = copyKey,
            action = action,
            unread = unread,
            detail = detail,
            configured = configured,
        )
        stage = deriveStage(kind)
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): BlankState {
        state = BlankState.Empty
        configured = false
        stage = RemindblankStage.Empty
        return state
    }

    private fun resolveKind(permGranted: Boolean, allRead: Boolean, noReminder: Boolean): BlankKind {
        if (!permGranted) return BlankKind.PERMISSION_MISSING
        if (allRead) return BlankKind.ALL_READ
        if (noReminder) return BlankKind.NO_REMINDER
        return BlankKind.NONE
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.PERMISSION_MISSING -> "remind.blank.permission"
        BlankKind.ALL_READ -> "remind.blank.all_read"
        BlankKind.NO_REMINDER -> "remind.blank.no_reminder"
        BlankKind.NONE -> ""
    }

    private fun actionOf(kind: BlankKind): BlankAction = when (kind) {
        BlankKind.PERMISSION_MISSING -> BlankAction.OPEN_SETTINGS
        BlankKind.ALL_READ -> BlankAction.RECOMMEND_BOOK
        BlankKind.NO_REMINDER -> BlankAction.BROWSE_SHELF
        BlankKind.NONE -> BlankAction.NONE
    }

    private fun deriveStage(kind: BlankKind): RemindblankStage {
        if (stats.invalidCount > 0 || kind == BlankKind.PERMISSION_MISSING) return RemindblankStage.Degraded
        if (kind == BlankKind.NONE) return RemindblankStage.Empty
        return RemindblankStage.Ready
    }
}
