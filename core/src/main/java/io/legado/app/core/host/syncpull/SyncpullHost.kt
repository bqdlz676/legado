package io.legado.app.core.host.syncpull

/**
 * 拉后合并状态机（纯 JVM，可单测）。
 * ① 两端都在保留较晚者；② 打平确定性留本地；③ 仅远端并入、仅本地保留；
 * ④ 期望齐备而两端缺失列待补；⑤ 空标识/负时刻/重复标识剔除；⑥ 四态，剔除过即 Degraded。
 *
 * 空态口径（D3/T2-a）：Empty 只由「尚无被接受落定事件」的显式配置标志判定，
 * 不用合并表为空隐式判空；剔除（坏标记）造成的 Degraded 不得被空态门控压成 Empty；
 * Reset 清配置标志与坏标记。
 */
class SyncpullHost {

    var state: PullState = PullState(emptyMap(), emptyList(), 0)
        private set

    var stage: PullStage = PullStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: PullMark = PullMark.PLAIN
        private set

    var lastHint: String = ""
        private set

    var stats: PullStats = PullStats.Empty
        private set

    private var configured: Boolean = false
    private var hasInvalid: Boolean = false

    fun dispatch(event: PullEvent): PullState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PullEvent.Merge -> onMerge(event.local, event.remote, event.expectedKeys, event.nowMs)
            is PullEvent.Fail -> onFail(event.reason)
            PullEvent.Reset -> onReset()
        }
    }

    private fun sanitize(raw: List<PullEntry>): Pair<Map<String, PullEntry>, Int> {
        val out = LinkedHashMap<String, PullEntry>()
        val seen = mutableSetOf<String>()
        var invalid = 0
        for (entry in raw) {
            val legal = entry.key.isNotBlank() && entry.modifiedMs >= 0 && seen.add(entry.key)
            if (!legal) {
                invalid += 1
                continue
            }
            out[entry.key] = entry
        }
        return out to invalid
    }

    private fun onMerge(
        localRaw: List<PullEntry>,
        remoteRaw: List<PullEntry>,
        expected: Set<String>,
        nowMs: Long,
    ): PullState {
        if (nowMs < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = PullMark.INVALID
            lastHint = "non-positive-clock"
            stage = PullStage.Failed
            reason = "clock-not-positive"
            return state
        }
        val (localMap, localInvalid) = sanitize(localRaw)
        val (remoteMap, remoteInvalid) = sanitize(remoteRaw)
        val invalid = localInvalid + remoteInvalid
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
            hasInvalid = true
        }
        if (localMap.isEmpty() && remoteMap.isEmpty()) {
            lastMark = PullMark.INVALID
            lastHint = "no-valid-entry"
            // 有剔除落账即视为已交互：坏标记造成的 Degraded 不被空态门控抢占。
            if (invalid > 0) {
                configured = true
            }
            refreshStage()
            return state
        }
        val merged = LinkedHashMap<String, PullEntry>()
        var localWon = 0
        var remoteWon = 0
        var added = 0
        val keys = LinkedHashSet(localMap.keys + remoteMap.keys)
        for (key in keys) {
            val localEntry = localMap[key]
            val remoteEntry = remoteMap[key]
            when {
                localEntry != null && remoteEntry == null -> merged[key] = localEntry
                remoteEntry != null && localEntry == null -> {
                    merged[key] = remoteEntry
                    added += 1
                }
                localEntry != null && remoteEntry != null -> {
                    if (remoteEntry.modifiedMs > localEntry.modifiedMs) {
                        merged[key] = remoteEntry
                        remoteWon += 1
                    } else {
                        merged[key] = localEntry
                        localWon += 1
                    }
                }
                else -> Unit
            }
        }
        val missing = expected.filter { key -> key.isNotBlank() && key !in merged }
        stats = stats.copy(
            localWon = stats.localWon + localWon,
            remoteWon = stats.remoteWon + remoteWon,
            addedCount = stats.addedCount + added,
            pendingMissingCount = stats.pendingMissingCount + missing.size,
        )
        configured = true
        state = PullState(merged, missing, merged.size)
        lastMark = when {
            missing.isNotEmpty() -> PullMark.PENDING_MISSING
            added > 0 -> PullMark.ADDED
            else -> PullMark.PLAIN
        }
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFail(reason: String): PullState {
        stage = PullStage.Failed
        this.reason = reason
        lastMark = PullMark.FAILED
        lastHint = "pull-failed"
        return state
    }

    private fun onReset(): PullState {
        state = PullState(emptyMap(), emptyList(), 0)
        configured = false
        hasInvalid = false
        reason = ""
        lastMark = PullMark.PLAIN
        lastHint = ""
        stage = PullStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == PullStage.Failed) return
        stage = when {
            !configured -> PullStage.Empty
            hasInvalid -> PullStage.Degraded
            else -> PullStage.Ready
        }
    }
}
