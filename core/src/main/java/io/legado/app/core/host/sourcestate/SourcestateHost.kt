package io.legado.app.core.host.sourcestate

/**
 * 书源启停状态机宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 变更口径：
 * - 单条切换：标识未解析则驳回，条目不动；命中且状态不同才计一次变更。
 * - 批量切换：未解析标识计入 missing；命中条目逐项落目标态，变更数按实际差异计。
 * - 状态快照保留录入次序；Failed 为终端语义：除 DataMissing / Reset 外事件驳回不动。
 */
class SourcestateHost {

    private val recorder = SourcestateStatsRecorder()

    private val entries = LinkedHashMap<String, SourceToggle>()
    private var state: StateHostState = StateHostState.Empty(emptyList(), 0, 0)
    private var mark: StateMark = StateMark.OK

    /** 投递一个状态事件，返回迁移回执。 */
    fun accept(event: StateEvent): StateResult {
        recorder.recordEvent()
        return when (event) {
            is StateEvent.DataReady -> onDataReady(event.entries)
            is StateEvent.DataMissing -> onDataMissing(event.reason)
            is StateEvent.SetEnabled -> onSingleSet(event.id, SourceToggle.Enabled)
            is StateEvent.SetDisabled -> onSingleSet(event.id, SourceToggle.Disabled)
            is StateEvent.SetPaused -> onSingleSet(event.id, SourceToggle.Paused)
            is StateEvent.BulkSet -> onBulkSet(event.target, event.ids)
            is StateEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SourcestateStats = recorder.snapshot()

    private fun onDataReady(entries: List<StateEntry>): StateResult {
        failedGuard()?.let { return it }
        this.entries.clear()
        for (entry in entries) {
            this.entries[entry.id] = entry.toggle
        }
        rebuild(changed = 0, missing = 0)
        return result()
    }

    private fun onDataMissing(reason: String): StateResult {
        state = StateHostState.Failed(reason)
        mark = StateMark.INVALID
        return StateResult(state, mark, reason)
    }

    private fun onSingleSet(id: String, target: SourceToggle): StateResult {
        failedGuard()?.let { return it }
        val prior = entries[id]
        if (prior == null) {
            recorder.recordRejected()
            mark = StateMark.INVALID
            return StateResult(state, mark, "标识未解析：$id")
        }
        val changed = if (prior != target) 1 else 0
        if (changed == 1) {
            entries[id] = target
            recorder.recordChanged()
        }
        rebuild(changed = changed, missing = 0)
        return result()
    }

    private fun onBulkSet(target: SourceToggle, ids: List<String>): StateResult {
        failedGuard()?.let { return it }
        recorder.recordBulk()
        var changed = 0
        var missing = 0
        for (id in ids) {
            val prior = entries[id]
            if (prior == null) {
                missing++
                recorder.recordMissing()
                continue
            }
            if (prior != target) {
                entries[id] = target
                changed++
                recorder.recordChanged()
            }
        }
        rebuild(changed = changed, missing = missing)
        return result()
    }

    private fun onReset(): StateResult {
        entries.clear()
        state = StateHostState.Empty(emptyList(), 0, 0)
        mark = StateMark.OK
        return StateResult(state, mark, null)
    }

    private fun failedGuard(): StateResult? {
        if (state !is StateHostState.Failed) return null
        recorder.recordRejected()
        return StateResult(state, StateMark.INVALID, "数据缺失态，事件被驳回")
    }

    private fun result(): StateResult = StateResult(state, mark, null)

    private fun rebuild(changed: Int, missing: Int) {
        val list = entries.map { StateEntry(it.key, it.value) }
        val next: StateHostState = when {
            list.isEmpty() -> StateHostState.Empty(list, changed, missing)
            missing > 0 -> StateHostState.Degraded(list, changed, missing)
            else -> StateHostState.Ready(list, changed, missing)
        }
        state = next
        mark = StateMark.OK
    }
}

/**
 * 状态机回执。
 *
 * @property state 迁移后的显式四态
 * @property mark 判定标记
 * @property reason 拦截原因；正常通过为 null
 */
data class StateResult(
    val state: StateHostState,
    val mark: StateMark,
    val reason: String?,
)
