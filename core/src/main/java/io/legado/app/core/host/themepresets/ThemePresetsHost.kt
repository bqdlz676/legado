package io.legado.app.core.host.themepresets

import io.legado.app.core.host.themepresets.CONTRAST_DIFF_FLOOR
import io.legado.app.core.host.themepresets.CUSTOM_PRESET_CAP
import io.legado.app.core.host.themepresets.PresetItem
import io.legado.app.core.host.themepresets.PresetsState
import io.legado.app.core.host.themepresets.ThemePresetsEvent
import io.legado.app.core.host.themepresets.ThemePresetsMark
import io.legado.app.core.host.themepresets.ThemePresetsStage
import io.legado.app.core.host.themepresets.ThemePresetsStats

/**
 * 主题预设面板状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 内置预设不可删除，`DeleteCustom` 命中 builtin 计 rejected（判据①）；
 * - 自定义名重名时追加「(2)」「(3)」后缀，计 renamed（判据②）；
 * - `Apply` 置 appliedId、清 dirty（判据③）；
 * - 对比度低于 [CONTRAST_DIFF_FLOOR] 计 lowContrast，仍落快照、允许应用（判据④）；
 * - 自定义条数达 [CUSTOM_PRESET_CAP] 再追加计 rejected（判据⑤）；
 * - 状态派生：有改名或对比不足为 Degraded；无预设为 Empty；非法输入为 Failed（判据⑥）。
 *
 * 边界兜底：应用 / 删除未知 id 不崩，计 rejected；复位只清状态，累计统计不清零。
 */
class ThemePresetsHost {

    /** 当前预设快照（不可变，外部只读）。 */
    var state: PresetsState = PresetsState(emptyList(), null, dirty = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ThemePresetsStage = ThemePresetsStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ThemePresetsMark = ThemePresetsMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThemePresetsStats = ThemePresetsStats.Empty
        private set

    private val items: MutableList<PresetItem> = mutableListOf()
    private var appliedId: String? = null
    private var dirty: Boolean = false
    private var hasRenamed: Boolean = false
    private var hasLowContrast: Boolean = false
    private var failed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ThemePresetsEvent): PresetsState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = ThemePresetsMark.PLAIN
        return when (event) {
            is ThemePresetsEvent.DataReady -> onDataReady(event.list)
            is ThemePresetsEvent.Apply -> onApply(event.id)
            is ThemePresetsEvent.AddCustom -> onAddCustom(event.item)
            is ThemePresetsEvent.DeleteCustom -> onDelete(event.id)
            ThemePresetsEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(list: List<PresetItem>): PresetsState {
        items.clear()
        items.addAll(list)
        failed = false
        hasRenamed = false
        hasLowContrast = false
        reason = null
        stage = deriveStage()
        return snapshot()
    }

    private fun onApply(id: String): PresetsState {
        val target = items.firstOrNull { it.id == id }
        if (target == null) {
            lastMark = ThemePresetsMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        appliedId = target.id
        dirty = false
        if (contrastDiff(target.bgArgb, target.fgArgb) < CONTRAST_DIFF_FLOOR) {
            hasLowContrast = true
            lastMark = ThemePresetsMark.LOW_CONTRAST
            stats = stats.copy(lowContrastCount = stats.lowContrastCount + 1)
        } else {
            lastMark = ThemePresetsMark.PLAIN
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onAddCustom(item: PresetItem): PresetsState {
        if (item.id.isBlank() || item.name.isBlank()) {
            failed = true
            reason = "自定义预设 id 或名称为空"
            lastMark = ThemePresetsMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = ThemePresetsStage.Failed
            return snapshot()
        }
        val customCount = items.count { !it.builtin }
        if (customCount >= CUSTOM_PRESET_CAP) {
            lastMark = ThemePresetsMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        val resolvedName = resolveFreeName(item.name)
        val renamed = resolvedName != item.name
        if (renamed) {
            hasRenamed = true
            lastMark = ThemePresetsMark.RENAMED
            stats = stats.copy(renamedCount = stats.renamedCount + 1)
        } else {
            lastMark = ThemePresetsMark.PLAIN
        }
        val stored = item.copy(name = resolvedName, builtin = false)
        items.add(stored)
        dirty = true
        stage = deriveStage()
        return snapshot()
    }

    private fun onDelete(id: String): PresetsState {
        val target = items.firstOrNull { it.id == id }
        if (target == null) {
            lastMark = ThemePresetsMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (target.builtin) {
            lastMark = ThemePresetsMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        items.remove(target)
        if (appliedId == id) {
            appliedId = null
        }
        dirty = true
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): PresetsState {
        items.clear()
        appliedId = null
        dirty = false
        failed = false
        hasRenamed = false
        hasLowContrast = false
        reason = null
        stage = ThemePresetsStage.Empty
        return snapshot()
    }

    /** 重名改名：基准名被占用时依次试「基准(2)」「基准(3)」直到空闲。 */
    private fun resolveFreeName(base: String): String {
        val occupied = items.map { it.name }.toSet()
        if (base !in occupied) {
            return base
        }
        var suffix = 2
        while ("$base($suffix)" in occupied) {
            suffix += 1
        }
        return "$base($suffix)"
    }

    private fun contrastDiff(bgArgb: Int, fgArgb: Int): Int {
        val dr = channelDiff(bgArgb, fgArgb, 16)
        val dg = channelDiff(bgArgb, fgArgb, 8)
        val db = channelDiff(bgArgb, fgArgb, 0)
        return dr + dg + db
    }

    private fun channelDiff(bgArgb: Int, fgArgb: Int, shift: Int): Int {
        val bg = (bgArgb ushr shift) and 0xFF
        val fg = (fgArgb ushr shift) and 0xFF
        return if (bg >= fg) bg - fg else fg - bg
    }

    private fun deriveStage(): ThemePresetsStage {
        if (failed) {
            return ThemePresetsStage.Failed
        }
        if (items.isEmpty()) {
            return ThemePresetsStage.Empty
        }
        if (hasRenamed || hasLowContrast) {
            return ThemePresetsStage.Degraded
        }
        return ThemePresetsStage.Ready
    }

    private fun snapshot(): PresetsState {
        state = PresetsState(
            items = items.toList(),
            appliedId = appliedId,
            dirty = dirty,
        )
        return state
    }
}
