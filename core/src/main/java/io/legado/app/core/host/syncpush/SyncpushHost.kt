package io.legado.app.core.host.syncpush

/**
 * 推前打包状态机（纯 JVM，可单测）。
 * ① 晚于 lastSyncedMs 进待推批次；② knownKeys 分新增/改动；③ 不晚于则已同步；
 * ④ 空标识/负时刻/重复标识剔除；⑤ 恰等时刻视为已同步；⑥ 四态，剔除过即 Degraded。
 *
 * 状态口径（D3）：Empty 只表示尚未被接受处理过的打包事件；一旦处理过 Pack，
 * 即使条目全被剔除/已同步，也不得再用「待推为空」隐式压回 Empty；出现剔除即 Degraded。
 */
class SyncpushHost {

    var state: PushState = PushState(false, emptyList(), 0, 0)
        private set

    var stage: PushStage = PushStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: PushMark = PushMark.PLAIN
        private set

    var lastHint: String = ""
        private set

    var stats: PushStats = PushStats.Empty
        private set

    /** 是否已有被接受处理的打包事件；Empty 以显式交互标志判定，而非待推计数为零。 */
    private var interacted: Boolean = false

    /** 本会话出现过被剔除条目（坏标记）；置位后保持 Degraded，Reset 才清。 */
    private var hasInvalid: Boolean = false

    fun dispatch(event: PushEvent): PushState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PushEvent.Pack -> onPack(event.entries, event.knownKeys, event.lastSyncedMs, event.nowMs)
            is PushEvent.Fail -> onFail(event.reason)
            PushEvent.Reset -> onReset()
        }
    }

    private fun onPack(raw: List<PushEntry>, known: Set<String>, lastSyncedMs: Long, nowMs: Long): PushState {
        if (nowMs < 0 || lastSyncedMs < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PushMark.INVALID
            lastHint = "non-positive-clock"
            stage = PushStage.Failed
            reason = "clock-not-positive"
            return state
        }
        interacted = true
        val valid = mutableListOf<PushEntry>()
        val seen = mutableSetOf<String>()
        var invalid = 0
        for (entry in raw) {
            val legal = entry.key.isNotBlank() && entry.modifiedMs >= 0 && seen.add(entry.key)
            if (!legal) {
                invalid += 1
                continue
            }
            valid.add(entry)
        }
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
            hasInvalid = true
        }
        if (valid.isEmpty()) {
            lastMark = PushMark.INVALID
            lastHint = "no-valid-entry"
            refreshStage()
            return state
        }
        val pending = mutableListOf<PushEntry>()
        var synced = 0
        var newCount = 0
        var changedCount = 0
        for (entry in valid) {
            if (entry.modifiedMs > lastSyncedMs) {
                pending.add(entry)
                if (entry.key in known) changedCount += 1 else newCount += 1
            } else {
                synced += 1
            }
        }
        stats = stats.copy(
            pendingCount = stats.pendingCount + pending.size,
            newCount = stats.newCount + newCount,
            changedCount = stats.changedCount + changedCount,
            alreadySyncedCount = stats.alreadySyncedCount + synced,
        )
        state = PushState(true, pending, pending.size, synced)
        lastMark = if (changedCount > 0) PushMark.CHANGED else PushMark.NEW
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFail(reason: String): PushState {
        stage = PushStage.Failed
        this.reason = reason
        lastMark = PushMark.FAILED
        lastHint = "push-failed"
        return state
    }

    private fun onReset(): PushState {
        state = PushState(false, emptyList(), 0, 0)
        interacted = false
        hasInvalid = false
        reason = ""
        lastMark = PushMark.PLAIN
        lastHint = ""
        stage = PushStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == PushStage.Failed) return
        stage = when {
            !interacted -> PushStage.Empty
            hasInvalid -> PushStage.Degraded
            else -> PushStage.Ready
        }
    }
}
