package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.core.host.backupselect.BackupselectHost
import io.legado.app.core.host.backupselect.BackupselectStats
import io.legado.app.core.host.backupselect.SelectEvent
import io.legado.app.core.host.backupselect.SelectItem
import io.legado.app.core.host.backupselect.SelectResult
import io.legado.app.core.host.backupselect.SelectSnapshot
import io.legado.app.core.host.backupselect.SelectStage

/**
 * 备份项选择器 app ↔ core 接线桥（纯 JVM，无容器 / 时钟 / IO 依赖）。
 *
 * 职责：把面板收集的条目清单与勾选动作翻译成 core [BackupselectHost] 选择事件；
 * 全选 / 反选只作用于可选项、未命中 NotFound、不可选项 Degraded、canStart 判定全部
 * 收口在 core，本桥不重复实现第二份选择规则。Host 为桥内部私有字段，构造缝可在测试替换。
 *
 * 口径边界：本桥只服务「备份与导入工具」面板；既有备份内容勾选（`BackupConfig`）
 * 偏好落盘链路保留未动，两者互不替换。
 */
class BackupSelectBridge(
    private val host: BackupselectHost = BackupselectHost(),
) {

    /** 装载条目，清空既有选择；空清单由 core 落 Empty。 */
    fun load(items: List<SelectItem>): SelectResult = host.accept(SelectEvent.Load(items))

    /** 全选：仅勾选可选项。 */
    fun selectAll(): SelectResult = host.accept(SelectEvent.SelectAll)

    /** 清空全部勾选。 */
    fun deselectAll(): SelectResult = host.accept(SelectEvent.DeselectAll)

    /** 反选：可选项逐一翻转，不可选项保持未选。 */
    fun invert(): SelectResult = host.accept(SelectEvent.Invert)

    /** 单项切换；id 未命中记 NotFound，不可选项记 Degraded。 */
    fun toggle(id: String): SelectResult = host.accept(SelectEvent.Toggle(id))

    /** 复位：清空条目与选择。 */
    fun reset(): SelectResult = host.accept(SelectEvent.Reset)

    /** 当前选择快照只读视图。 */
    fun snapshot(): SelectSnapshot = host.snapshot()

    /** 当前宿主显式状态枚举。 */
    fun stage(): SelectStage = host.stage()

    /** 当前累计统计只读快照。 */
    fun stats(): BackupselectStats = host.stats()
}
