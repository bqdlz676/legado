package io.legado.app.core.host.backupdiff

/**
 * 备份与本地差异状态机（纯 JVM，可单测；不读系统钟、不碰文件系统）。
 * 本地无时戳归新增；备份时戳较新归覆盖；备份不新于本地归保留。
 * 本地较新且备份侧存在的条目列入冲突清单，提示恢复会覆盖本地较新数据。
 */
class BackupdiffHost {

    private var source: List<DiffEntry> = emptyList()
    private var snapshot: DiffSnapshot = emptySnapshot()
    private var stage: DiffStage = DiffStage.Empty
    private val recorder = BackupdiffStatsRecorder()

    /** 投递事件，返回比对回执；数据就绪、比对、复位统一在此分派，外部不直接改内部源条目，保证三类清单口径收口一处。 */
    fun accept(event: DiffEvent): DiffResult {
        recorder.recordEvent()
        return when (event) {
            is DiffEvent.DataReady -> onDataReady(event.entries)
            is DiffEvent.Compare -> onCompare(event.nowMs)
            is DiffEvent.Reset -> onReset()
        }
    }

    /** 当前差异快照只读视图。 */
    fun snapshot(): DiffSnapshot = snapshot

    /** 当前宿主四态只读暴露；只回不可变状态引用，外部拿不到对象去改写内部状态机。 */
    fun stage(): DiffStage = stage

    /** 当前累计统计只读快照；计数拷成不可变对象，之后再比对不影响这份旧快照。 */
    fun stats(): BackupdiffStats = recorder.snapshot()

    private fun onDataReady(entries: List<DiffEntry>): DiffResult {
        source = entries
        stage = if (entries.isEmpty()) DiffStage.Empty else DiffStage.Ready
        return DiffResult(snapshot, DiffMark.Ok, "")
    }

    private fun onCompare(nowMs: Long): DiffResult {
        if (source.isEmpty()) {
            stage = DiffStage.Empty
            snapshot = emptySnapshot()
            recorder.settle(snapshot, nowMs)
            return DiffResult(snapshot, DiffMark.EmptySource, "无差异条目源")
        }
        val valid = source.filter { isValid(it) }
        val invalid = source.size - valid.size
        if (valid.isEmpty()) {
            snapshot = emptySnapshot()
            stage = DiffStage.Failed
            recorder.recordInvalid()
            recorder.settle(snapshot, nowMs)
            return DiffResult(snapshot, DiffMark.Invalid, "条目全部非法")
        }
        snapshot = classify(valid)
        recorder.settle(snapshot, nowMs)
        return when {
            invalid > 0 -> {
                stage = DiffStage.Degraded
                DiffResult(snapshot, DiffMark.Degraded, "含被跳过的非法条目")
            }
            else -> {
                stage = DiffStage.Ready
                DiffResult(snapshot, DiffMark.Ok, "")
            }
        }
    }

    private fun onReset(): DiffResult {
        source = emptyList()
        snapshot = emptySnapshot()
        stage = DiffStage.Empty
        return DiffResult(snapshot, DiffMark.Ok, "")
    }

    /** 纯函数比对：入参已校验条目，出参三类清单与冲突清单；不持有外部状态。 */
    fun classify(valid: List<DiffEntry>): DiffSnapshot {
        val added = mutableListOf<DiffEntry>()
        val overwritten = mutableListOf<DiffEntry>()
        val kept = mutableListOf<DiffEntry>()
        val conflicts = mutableListOf<String>()
        for (entry in valid) {
            when {
                entry.localMs == 0L -> added.add(entry)
                entry.backupMs > entry.localMs -> overwritten.add(entry)
                entry.backupMs == entry.localMs -> kept.add(entry)
                else -> {
                    kept.add(entry)
                    if (entry.backupMs > 0L) {
                        conflicts.add(entry.id)
                    }
                }
            }
        }
        return DiffSnapshot(
            added = added,
            overwritten = overwritten,
            kept = kept,
            conflictIds = conflicts,
            total = valid.size,
        )
    }

    private fun isValid(entry: DiffEntry): Boolean {
        return entry.id.isNotBlank() && entry.backupMs >= 0L && entry.localMs >= 0L
    }

    private fun emptySnapshot(): DiffSnapshot = DiffSnapshot(
        added = emptyList(),
        overwritten = emptyList(),
        kept = emptyList(),
        conflictIds = emptyList(),
        total = 0,
    )
}
