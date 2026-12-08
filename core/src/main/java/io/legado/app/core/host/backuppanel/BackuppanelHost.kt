package io.legado.app.core.host.backuppanel

/**
 * 备份面板装配状态机（纯 JVM，可单测；不读系统钟、不碰文件系统）。
 * 四类条目（书库/进度/书签/设置）进入后逐条校验：标签非空、体积估计非负；
 * 非法条目剔除并降级；体积合计、可跳过计数均在有效条目上计算。
 */
class BackuppanelHost {

    private var source: List<PanelEntry> = emptyList()
    private var snapshot: PanelSnapshot = emptySnapshot()
    private var stage: PanelStage = PanelStage.Empty
    private val recorder = BackuppanelStatsRecorder()

    /** 投递事件，返回装配回执；数据就绪、装配、复位统一在此分派，外部不直接改内部源条目，保证体积与可跳过口径收口一处。 */
    fun accept(event: PanelEvent): PanelResult {
        recorder.recordEvent()
        return when (event) {
            is PanelEvent.DataReady -> onDataReady(event.entries)
            is PanelEvent.Assemble -> onAssemble(event.nowMs)
            is PanelEvent.Reset -> onReset()
        }
    }

    /** 当前装配快照只读视图。 */
    fun snapshot(): PanelSnapshot = snapshot

    /** 当前宿主四态只读暴露；只回不可变状态引用，外部拿不到对象去改写内部状态机。 */
    fun stage(): PanelStage = stage

    /** 当前累计统计只读快照；计数拷成不可变对象，之后再装配不影响这份旧快照。 */
    fun stats(): BackuppanelStats = recorder.snapshot()

    private fun onDataReady(entries: List<PanelEntry>): PanelResult {
        source = entries
        stage = if (entries.isEmpty()) PanelStage.Empty else PanelStage.Ready
        return PanelResult(snapshot, PanelMark.Ok, "")
    }

    private fun onAssemble(nowMs: Long): PanelResult {
        if (source.isEmpty()) {
            stage = PanelStage.Empty
            snapshot = emptySnapshot()
            recorder.settleSnapshot(snapshot, nowMs)
            return PanelResult(snapshot, PanelMark.EmptySource, "无备份条目源")
        }
        val valid = source.filter { isValid(it) }
        val invalid = source.size - valid.size
        if (valid.isEmpty()) {
            snapshot = emptySnapshot().copy(invalidEntries = invalid)
            stage = PanelStage.Failed
            recorder.recordInvalid()
            recorder.settleSnapshot(snapshot, nowMs)
            return PanelResult(snapshot, PanelMark.Invalid, "条目全部非法")
        }
        snapshot = assemble(valid)
        snapshot = snapshot.copy(invalidEntries = invalid)
        recorder.settleSnapshot(snapshot, nowMs)
        return when {
            invalid > 0 -> {
                stage = PanelStage.Degraded
                PanelResult(snapshot, PanelMark.Degraded, "含被剔除的非法条目")
            }
            else -> {
                stage = PanelStage.Ready
                PanelResult(snapshot, PanelMark.Ok, "")
            }
        }
    }

    private fun onReset(): PanelResult {
        source = emptyList()
        snapshot = emptySnapshot()
        stage = PanelStage.Empty
        return PanelResult(snapshot, PanelMark.Ok, "")
    }

    /** 纯函数装配：入参已校验的有效条目，出参快照；不持有外部状态。 */
    fun assemble(valid: List<PanelEntry>): PanelSnapshot {
        var bytes = 0
        var skippable = 0
        for (entry in valid) {
            bytes += entry.estimatedBytes
            if (entry.skippable) {
                skippable += 1
            }
        }
        return PanelSnapshot(
            entries = valid,
            totalEntries = valid.size,
            skippableEntries = skippable,
            estimatedBytes = bytes,
            invalidEntries = 0,
        )
    }

    /** 按分类统计条目数；分类无源返回 0。展示层按分类直取计数，不必自己遍历快照再归类。 */
    fun countByCategory(category: BackupCategory): Int {
        var count = 0
        for (entry in snapshot.entries) {
            if (entry.category == category) {
                count += 1
            }
        }
        return count
    }

    private fun isValid(entry: PanelEntry): Boolean {
        return entry.label.isNotBlank() && entry.estimatedBytes >= 0
    }

    private fun emptySnapshot(): PanelSnapshot = PanelSnapshot(
        entries = emptyList(),
        totalEntries = 0,
        skippableEntries = 0,
        estimatedBytes = 0,
        invalidEntries = 0,
    )
}
