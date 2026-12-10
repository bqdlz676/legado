package io.legado.app.core.host.backupselect

/**
 * 备份选择状态机（纯 JVM，可单测；不读系统钟、不碰文件系统）。
 * 全选/反选只作用于 selectable 条目；单项切换未命中报 NotFound，不可选项忽略并降级。
 * 可开始条件：选中数大于 0；未选定时原因固定为“未选择任何备份项”。
 */
class BackupselectHost {

    private var items: List<SelectItem> = emptyList()
    private val selected = LinkedHashSet<String>()
    private var snapshot: SelectSnapshot = emptySnapshot()
    private var stage: SelectStage = SelectStage.Empty
    private val recorder = BackupselectStatsRecorder()

    /** 投递事件，返回选择回执；装载、全选、清空、反选、单项切换、复位统一在此分派，外部不直接改内部选择集合，保证可选项口径收口一处。 */
    fun accept(event: SelectEvent): SelectResult {
        recorder.recordEvent()
        recorder.recordAction(actionName(event))
        return when (event) {
            is SelectEvent.Load -> onLoad(event.items)
            is SelectEvent.SelectAll -> onSelectAll()
            is SelectEvent.DeselectAll -> onDeselectAll()
            is SelectEvent.Invert -> onInvert()
            is SelectEvent.Toggle -> onToggle(event.id)
            is SelectEvent.Reset -> onReset()
        }
    }

    /** 当前选择快照只读视图。 */
    fun snapshot(): SelectSnapshot = snapshot

    /** 当前宿主四态只读暴露；只回不可变状态引用，外部拿不到对象去改写内部状态机。 */
    fun stage(): SelectStage = stage

    /** 当前累计统计只读快照；计数拷成不可变对象，之后再操作不影响这份旧快照。 */
    fun stats(): BackupselectStats = recorder.snapshot()

    private fun onLoad(items: List<SelectItem>): SelectResult {
        this.items = items
        selected.clear()
        if (items.isEmpty()) {
            stage = SelectStage.Empty
            snapshot = emptySnapshot()
            recorder.settle(selected.size, items.size, selectableOf(items).size)
            return SelectResult(snapshot, SelectMark.EmptySource, "无备份条目源")
        }
        stage = SelectStage.Ready
        snapshot = buildSnapshot()
        recorder.settle(selected.size, items.size, selectableOf(items).size)
        return SelectResult(snapshot, SelectMark.Ok, "")
    }

    private fun onSelectAll(): SelectResult {
        if (items.isEmpty()) {
            return emptySourceResult()
        }
        val selectable = selectableOf(items)
        if (selectable.isEmpty()) {
            stage = SelectStage.Degraded
            snapshot = buildSnapshot()
            recorder.settle(selected.size, items.size, 0)
            return SelectResult(snapshot, SelectMark.NoSelectable, "无可勾选的备份条目")
        }
        selected.clear()
        for (item in selectable) {
            selected.add(item.id)
        }
        stage = SelectStage.Ready
        snapshot = buildSnapshot()
        recorder.settle(selected.size, items.size, selectable.size)
        return SelectResult(snapshot, SelectMark.Ok, "")
    }

    private fun onDeselectAll(): SelectResult {
        selected.clear()
        snapshot = buildSnapshot()
        recorder.settle(selected.size, items.size, selectableOf(items).size)
        return SelectResult(snapshot, SelectMark.Ok, "")
    }

    private fun onInvert(): SelectResult {
        if (items.isEmpty()) {
            return emptySourceResult()
        }
        for (item in items) {
            if (!item.selectable) {
                continue
            }
            if (selected.contains(item.id)) {
                selected.remove(item.id)
            } else {
                selected.add(item.id)
            }
        }
        stage = SelectStage.Ready
        snapshot = buildSnapshot()
        recorder.settle(selected.size, items.size, selectableOf(items).size)
        return SelectResult(snapshot, SelectMark.Ok, "")
    }

    private fun onToggle(id: String): SelectResult {
        if (items.isEmpty()) {
            return emptySourceResult()
        }
        val match = items.firstOrNull { it.id == id }
        if (match == null) {
            snapshot = buildSnapshot()
            recorder.settle(selected.size, items.size, selectableOf(items).size)
            return SelectResult(snapshot, SelectMark.NotFound, "条目未命中：$id")
        }
        if (!match.selectable) {
            stage = SelectStage.Degraded
            snapshot = buildSnapshot()
            recorder.settle(selected.size, items.size, selectableOf(items).size)
            return SelectResult(snapshot, SelectMark.Degraded, "该条目不可勾选：$id")
        }
        if (selected.contains(id)) {
            selected.remove(id)
        } else {
            selected.add(id)
        }
        stage = SelectStage.Ready
        snapshot = buildSnapshot()
        recorder.settle(selected.size, items.size, selectableOf(items).size)
        return SelectResult(snapshot, SelectMark.Ok, "")
    }

    private fun onReset(): SelectResult {
        items = emptyList()
        selected.clear()
        snapshot = emptySnapshot()
        stage = SelectStage.Empty
        return SelectResult(snapshot, SelectMark.Ok, "")
    }

    private fun emptySourceResult(): SelectResult {
        stage = SelectStage.Empty
        snapshot = emptySnapshot()
        recorder.settle(0, 0, 0)
        return SelectResult(snapshot, SelectMark.EmptySource, "无备份条目源")
    }

    private fun buildSnapshot(): SelectSnapshot {
        val ordered = items.filter { selected.contains(it.id) }.map { it.id }
        val canStart = ordered.isNotEmpty()
        val reason = if (canStart) "" else "未选择任何备份项"
        return SelectSnapshot(
            selectedIds = ordered,
            selectedCount = ordered.size,
            totalCount = items.size,
            selectableCount = selectableOf(items).size,
            canStart = canStart,
            reason = reason,
        )
    }

    private fun selectableOf(list: List<SelectItem>): List<SelectItem> = list.filter { it.selectable }

    private fun actionName(event: SelectEvent): String = when (event) {
        is SelectEvent.Load -> "Load"
        is SelectEvent.SelectAll -> "SelectAll"
        is SelectEvent.DeselectAll -> "DeselectAll"
        is SelectEvent.Invert -> "Invert"
        is SelectEvent.Toggle -> "Toggle"
        is SelectEvent.Reset -> "Reset"
    }

    private fun emptySnapshot(): SelectSnapshot = SelectSnapshot(
        selectedIds = emptyList(),
        selectedCount = 0,
        totalCount = 0,
        selectableCount = 0,
        canStart = false,
        reason = "未选择任何备份项",
    )
}
