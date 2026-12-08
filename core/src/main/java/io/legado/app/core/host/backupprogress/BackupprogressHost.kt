package io.legado.app.core.host.backupprogress

/**
 * 恢复进度映射状态机（纯 JVM，可单测；不读系统钟、不碰文件系统）。
 * 条目序号映射到 0–100 整数百分比与当前项名；负序号钳到 0，超末项钳到末项。
 * 完成判定：序号达到末项；完成时百分比固定 100。
 */
class BackupprogressHost {

    private var items: List<ProgressItem> = emptyList()
    private var index: Int = 0
    private var snapshot: ProgressSnapshot = emptySnapshot()
    private var stage: ProgressStage = ProgressStage.Empty
    private val recorder = BackupprogressStatsRecorder()

    /** 投递事件，返回进度回执；装载、推进、定位、复位统一在此分派，外部不直接改内部条目表，保证序号钳位与百分比口径收口一处。 */
    fun accept(event: ProgressEvent): ProgressResult {
        recorder.recordEvent()
        return when (event) {
            is ProgressEvent.Load -> onLoad(event.items)
            is ProgressEvent.Advance -> onAdvance(event.step, event.nowMs)
            is ProgressEvent.Seek -> onSeek(event.index, event.nowMs)
            is ProgressEvent.Reset -> onReset()
        }
    }

    /** 当前进度快照只读视图。 */
    fun snapshot(): ProgressSnapshot = snapshot

    /** 当前宿主四态只读暴露；只回不可变状态引用，外部拿不到对象去改写内部状态机。 */
    fun stage(): ProgressStage = stage

    /** 当前累计统计只读快照；计数拷成不可变对象，之后再推进不影响这份旧快照。 */
    fun stats(): BackupprogressStats = recorder.snapshot()

    private fun onLoad(items: List<ProgressItem>): ProgressResult {
        this.items = items
        index = 0
        if (items.isEmpty()) {
            stage = ProgressStage.Empty
            snapshot = emptySnapshot()
            recorder.settle(snapshot, 0L)
            return ProgressResult(snapshot, ProgressMark.EmptySource, "无待恢复条目")
        }
        stage = ProgressStage.Ready
        snapshot = buildSnapshot()
        recorder.settle(snapshot, 0L)
        return ProgressResult(snapshot, ProgressMark.Ok, "")
    }

    private fun onAdvance(step: Int, nowMs: Long): ProgressResult {
        if (items.isEmpty()) {
            stage = ProgressStage.Empty
            snapshot = emptySnapshot()
            recorder.settle(snapshot, nowMs)
            return ProgressResult(snapshot, ProgressMark.EmptySource, "无待恢复条目")
        }
        val requested = index + step
        return moveTo(requested, nowMs)
    }

    private fun onSeek(target: Int, nowMs: Long): ProgressResult {
        if (items.isEmpty()) {
            stage = ProgressStage.Empty
            snapshot = emptySnapshot()
            recorder.settle(snapshot, nowMs)
            return ProgressResult(snapshot, ProgressMark.EmptySource, "无待恢复条目")
        }
        return moveTo(target, nowMs)
    }

    private fun moveTo(requested: Int, nowMs: Long): ProgressResult {
        val total = items.size
        if (total <= 0) {
            stage = ProgressStage.Failed
            snapshot = emptySnapshot()
            recorder.recordInvalid()
            recorder.settle(snapshot, nowMs)
            return ProgressResult(snapshot, ProgressMark.InvalidTotal, "条目总数非正")
        }
        val clamped = clampIndex(requested, total)
        val outOfRange = requested < 0 || requested >= total
        index = clamped
        snapshot = buildSnapshot()
        recorder.settle(snapshot, nowMs)
        return when {
            outOfRange -> {
                stage = ProgressStage.Degraded
                ProgressResult(snapshot, ProgressMark.OutOfRange, "序号越界已钳位")
            }
            else -> {
                stage = ProgressStage.Ready
                ProgressResult(snapshot, ProgressMark.Ok, "")
            }
        }
    }

    private fun onReset(): ProgressResult {
        items = emptyList()
        index = 0
        snapshot = emptySnapshot()
        stage = ProgressStage.Empty
        return ProgressResult(snapshot, ProgressMark.Ok, "")
    }

    /** 纯函数百分比映射：序号与总数入参，出参 0–100 整数；不持有外部状态。 */
    fun percentAt(index: Int, total: Int): Int {
        if (total <= 0) {
            return 0
        }
        val clamped = clampIndex(index, total)
        if (clamped >= total - 1) {
            return 100
        }
        val raw = clamped * 100 / total
        return raw.coerceIn(0, 100)
    }

    private fun buildSnapshot(): ProgressSnapshot {
        val total = items.size
        val name = if (index in 0 until total) items[index].name else ""
        val done = total > 0 && index >= total - 1
        return ProgressSnapshot(
            index = index,
            total = total,
            percent = percentAt(index, total),
            currentName = name,
            done = done,
        )
    }

    private fun clampIndex(requested: Int, total: Int): Int {
        if (requested < 0) {
            return 0
        }
        if (requested >= total) {
            return total - 1
        }
        return requested
    }

    private fun emptySnapshot(): ProgressSnapshot = ProgressSnapshot(
        index = 0,
        total = 0,
        percent = 0,
        currentName = "",
        done = false,
    )
}
