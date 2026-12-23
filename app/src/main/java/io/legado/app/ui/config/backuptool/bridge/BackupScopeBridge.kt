package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.ui.config.backuptool.state.BackupScopeGroup
import io.legado.app.ui.config.backuptool.state.ScopeSelection

/**
 * 范围选择桥（X76 二期）：五分组勾选态收口，产出导出计划的分组切片。
 *
 * 职责边界：
 *  - 只持有勾选集合与派生计划（内容键 / 落包文件），不直读 DAO、不碰偏好落盘；
 *  - 通用选择门控（全选 / 反选 / 不可选降级）由 core `backupselect` Host 承担，本桥不抄第二份规则；
 *  - 旧 [BackupSelectBridge] 及其 core Host 保留给既有单测与旧面板契约，本桥是二期范围选择的新入口。
 */
class BackupScopeBridge(
    initial: ScopeSelection = ScopeSelection.DEFAULT,
) {
    private var selection: ScopeSelection = initial

    /** 单组勾选翻转。 */
    fun toggle(group: BackupScopeGroup) {
        val next = selection.checked.toMutableMap()
        next[group] = next[group] != true
        selection = ScopeSelection(next)
    }

    /** 全选：五组全部勾上。 */
    fun selectAll() {
        selection = ScopeSelection(BackupScopeGroup.entries.associateWith { true })
    }

    /** 清空：五组全部取消。 */
    fun deselectAll() {
        selection = ScopeSelection(BackupScopeGroup.entries.associateWith { false })
    }

    /** 反选：逐组翻转，无可选项概念（二期五组均可勾）。 */
    fun invert() {
        selection = ScopeSelection(
            BackupScopeGroup.entries.associateWith { group -> selection.checked[group] != true },
        )
    }

    /** 当前勾选快照只读视图。 */
    fun snapshot(): ScopeSelection = selection

    /** 可否发起导出：至少勾一组。 */
    fun canStart(): Boolean = selection.canStart

    /** 不可开始原因；可开始时为空串。 */
    fun reason(): String = selection.reason
}
