package io.legado.app.core.host.fontlistpane

import io.legado.app.core.host.fontlistpane.FontItem
import io.legado.app.core.host.fontlistpane.FontListPaneEvent
import io.legado.app.core.host.fontlistpane.FontListPaneMark
import io.legado.app.core.host.fontlistpane.FontListPaneStage
import io.legado.app.core.host.fontlistpane.FontListPaneStats
import io.legado.app.core.host.fontlistpane.FontListState

/**
 * 字体列表面板状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 筛选词对家族名大小写不敏感包含匹配，空词不过滤（判据①）；
 * - 选中即独占：目标置中、其余 selected 清 false，计 exclusive（判据②）；
 * - 选中不存在的家族计 rejected（判据③）；
 * - 缺失标记只移出可选集合，条目仍留在 items，计 missing（判据④）；
 * - 载入时 sizeBytes < 0 归一为 0，计 invalid（判据⑤）；
 * - 状态派生：有缺失或非法为 Degraded；无字体为 Empty；其余 Ready（判据⑥）。
 *
 * 边界兜底：选中缺失家族按不可选驳回；复位只清状态，累计统计不清零。
 */
class FontListPaneHost {

    /** 当前字体列表快照（不可变，外部只读）。 */
    var state: FontListState = FontListState(emptyList(), filter = "", missing = emptyList())
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FontListPaneStage = FontListPaneStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FontListPaneMark = FontListPaneMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontListPaneStats = FontListPaneStats.Empty
        private set

    private val items: MutableList<FontItem> = mutableListOf()
    private val missing: MutableSet<String> = mutableSetOf()
    private var filter: String = ""
    private var hasInvalid: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FontListPaneEvent): FontListState {
        if (event !is FontListPaneEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        lastMark = FontListPaneMark.PLAIN
        return when (event) {
            is FontListPaneEvent.DataReady -> onDataReady(event.list)
            is FontListPaneEvent.SetFilter -> onSetFilter(event.text)
            is FontListPaneEvent.Select -> onSelect(event.family)
            is FontListPaneEvent.MarkMissing -> onMarkMissing(event.list)
            FontListPaneEvent.Reset -> onReset()
        }
    }

    /** 当前可见条目：不在缺失集合内且命中筛选词；缺失标记只移出可选集合，条目仍留在 items。 */
    fun visibleItems(): List<FontItem> = items.filter { it.family !in missing && matches(it.family) }

    private fun onDataReady(list: List<FontItem>): FontListState {
        items.clear()
        missing.clear()
        var invalid = 0
        for (raw in list) {
            val normalizedSize = if (raw.sizeBytes < 0) 0L else raw.sizeBytes
            if (raw.sizeBytes < 0) {
                invalid += 1
            }
            items.add(raw.copy(sizeBytes = normalizedSize, selected = false))
        }
        if (invalid > 0) {
            hasInvalid = true
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onSetFilter(text: String): FontListState {
        filter = text.trim()
        return snapshot()
    }

    private fun onSelect(family: String): FontListState {
        val target = items.firstOrNull { it.family == family }
        if (target == null) {
            lastMark = FontListPaneMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (family in missing) {
            lastMark = FontListPaneMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        for (index in items.indices) {
            val entry = items[index]
            if (entry.selected) {
                items[index] = entry.copy(selected = false)
            }
        }
        val targetIndex = items.indexOfFirst { it.family == family }
        items[targetIndex] = items[targetIndex].copy(selected = true)
        lastMark = FontListPaneMark.EXCLUSIVE
        stats = stats.copy(exclusiveCount = stats.exclusiveCount + 1)
        return snapshot()
    }

    private fun onMarkMissing(list: List<String>): FontListState {
        var added = 0
        for (family in list) {
            val known = items.any { it.family == family }
            if (known && family !in missing) {
                missing.add(family)
                added += 1
            }
        }
        if (added > 0) {
            lastMark = FontListPaneMark.MISSING
            stats = stats.copy(missingCount = stats.missingCount + added)
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): FontListState {
        items.clear()
        missing.clear()
        filter = ""
        stage = FontListPaneStage.Empty
        return snapshot()
    }

    private fun matches(family: String): Boolean {
        if (filter.isEmpty()) {
            return true
        }
        return family.contains(filter, ignoreCase = true)
    }

    private fun deriveStage(): FontListPaneStage {
        if (items.isEmpty()) {
            return FontListPaneStage.Empty
        }
        if (missing.isNotEmpty() || hasInvalid) {
            return FontListPaneStage.Degraded
        }
        return FontListPaneStage.Ready
    }

    private fun snapshot(): FontListState {
        val next = FontListState(
            items = items.toList(),
            filter = filter,
            missing = missing.toList(),
        )
        state = next
        return next
    }
}
