package io.legado.app.core.host.syncconflict

/**
 * 冲突判定状态机（纯 JVM，可单测）。
 * ① 两端相对基线都改且时刻不同判冲突；② 胜者取时刻较晚一端；③ 仅一端改动则该端胜；
 * ④ 两端未改动沿留基线；⑤ 空标识/负时刻/重复标识剔除；⑥ 四态，剔除过即 Degraded。
 */
class SyncconflictHost {

    var state: ConflictState = ConflictState(emptyMap(), 0, 0, 0, 0)
        private set

    var stage: ConflictStage = ConflictStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: ConflictMark = ConflictMark.PLAIN
        private set

    var lastHint: String = ""
        private set

    var stats: ConflictStats = ConflictStats.Empty
        private set

    private var configured: Boolean = false
    private var hasInvalid: Boolean = false

    fun dispatch(event: ConflictEvent): ConflictState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ConflictEvent.Judge -> onJudge(event.local, event.remote, event.baseline, event.nowMs)
            is ConflictEvent.Fail -> onFail(event.reason)
            ConflictEvent.Reset -> onReset()
        }
    }

    private fun sanitize(raw: List<ConflictEntry>): Pair<Map<String, ConflictEntry>, Int> {
        val out = LinkedHashMap<String, ConflictEntry>()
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

    /** 条目相对基线是否改动：基线缺失视为新增，否则内容或时刻任一不同即改动。 */
    private fun changed(entry: ConflictEntry, baseline: ConflictEntry?): Boolean {
        if (baseline == null) return true
        return entry.payload != baseline.payload || entry.modifiedMs != baseline.modifiedMs
    }

    private fun side(entry: ConflictEntry?): SideValue =
        if (entry == null) SideValue.Absent else SideValue.Present(entry)

    private fun record(
        key: String,
        baseEntry: ConflictEntry?,
        localEntry: ConflictEntry?,
        remoteEntry: ConflictEntry?,
        winner: String,
        status: String,
    ) = ConflictRecord(key, side(baseEntry), side(localEntry), side(remoteEntry), winner, status)

    private fun onJudge(
        localRaw: List<ConflictEntry>,
        remoteRaw: List<ConflictEntry>,
        baselineRaw: List<ConflictEntry>,
        nowMs: Long,
    ): ConflictState {
        if (nowMs < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ConflictMark.INVALID
            lastHint = "non-positive-clock"
            stage = ConflictStage.Failed
            reason = "clock-not-positive"
            return state
        }
        val (localMap, localInvalid) = sanitize(localRaw)
        val (remoteMap, remoteInvalid) = sanitize(remoteRaw)
        val (baseMap, baseInvalid) = sanitize(baselineRaw)
        val invalid = localInvalid + remoteInvalid + baseInvalid
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
            hasInvalid = true
        }
        if (localMap.isEmpty() && remoteMap.isEmpty() && baseMap.isEmpty()) {
            lastMark = ConflictMark.INVALID
            lastHint = "no-valid-entry"
            refreshStage()
            return state
        }
        val records = LinkedHashMap<String, ConflictRecord>()
        var conflict = 0
        var localWon = 0
        var remoteWon = 0
        var clean = 0
        var sawConflict = false
        val keys = LinkedHashSet(localMap.keys + remoteMap.keys + baseMap.keys)
        for (key in keys) {
            val localEntry = localMap[key]
            val remoteEntry = remoteMap[key]
            val baseEntry = baseMap[key]
            // 直接在条件里判空并调 changed()：编译器据此把条目智能转非空，避免「已判空再判空」的恒真冗余条件。
            val rec: ConflictRecord
            when {
                localEntry != null && remoteEntry != null &&
                    changed(localEntry, baseEntry) && changed(remoteEntry, baseEntry) &&
                    localEntry.modifiedMs != remoteEntry.modifiedMs -> {
                    val winner = if (localEntry.modifiedMs > remoteEntry.modifiedMs) "local" else "remote"
                    conflict += 1
                    sawConflict = true
                    rec = record(key, baseEntry, localEntry, remoteEntry, winner, "conflict")
                }
                localEntry != null && changed(localEntry, baseEntry) -> {
                    localWon += 1
                    rec = record(key, baseEntry, localEntry, remoteEntry, "local", "local-fresh")
                }
                remoteEntry != null && changed(remoteEntry, baseEntry) -> {
                    remoteWon += 1
                    rec = record(key, baseEntry, localEntry, remoteEntry, "remote", "remote-fresh")
                }
                else -> {
                    clean += 1
                    rec = record(key, baseEntry, localEntry, remoteEntry, "baseline", "clean")
                }
            }
            records[key] = rec
        }
        stats = stats.copy(
            conflictCount = stats.conflictCount + conflict,
            localWon = stats.localWon + localWon,
            remoteWon = stats.remoteWon + remoteWon,
            cleanCount = stats.cleanCount + clean,
        )
        configured = true
        state = ConflictState(records, conflict, localWon, remoteWon, clean)
        lastMark = when {
            sawConflict -> ConflictMark.CONFLICT
            localWon > 0 -> ConflictMark.LOCAL_FRESH
            remoteWon > 0 -> ConflictMark.REMOTE_FRESH
            else -> ConflictMark.CLEAN
        }
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFail(reason: String): ConflictState {
        stage = ConflictStage.Failed
        this.reason = reason
        lastMark = ConflictMark.FAILED
        lastHint = "conflict-failed"
        return state
    }

    private fun onReset(): ConflictState {
        state = ConflictState(emptyMap(), 0, 0, 0, 0)
        configured = false
        hasInvalid = false
        reason = ""
        lastMark = ConflictMark.PLAIN
        lastHint = ""
        stage = ConflictStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == ConflictStage.Failed) return
        stage = when {
            !configured || state.records.isEmpty() -> ConflictStage.Empty
            hasInvalid -> ConflictStage.Degraded
            else -> ConflictStage.Ready
        }
    }
}
