package io.legado.app.ui.config.backuptool

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.backupselect.SelectItem
import io.legado.app.core.host.backupselect.SelectStage
import io.legado.app.core.host.exportrange.RangeEntry
import io.legado.app.core.host.exportrange.rangeKey
import io.legado.app.core.host.importqueue.ImportTask
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.config.backuptool.bridge.BackupSelectBridge
import io.legado.app.ui.config.backuptool.bridge.ExportRangeBridge
import io.legado.app.ui.config.backuptool.bridge.ImportQueueBridge

/**
 * 备份与导入工具面板宿主：把设置页注册行（[BackupToolRoute]）分发到对应 core Host 面板。
 *
 * 接线口径：
 *  - 注册点在 B3 设置页「备份与云同步」分组（`b3BackupToolRows`）；点击经
 *    `openBackupTool(route)` 上交设置页宿主挂面板；本宿主不读偏好、不碰数据库。
 *  - 每个面板内部构造对应桥，桥把输入翻译成 core 事件；面板只回读 core 状态 / 统计做展示，
 *    不重复实现 core 判定规则。
 *  - 空态（core 尚未收到有效记录）落 [InkEmptyState] 兜底文案；失败 / 拒收态保留上次结果并
 *    显式回告 reason / hint，不留白页。
 */
@Composable
fun BackupToolPanelHost(route: BackupToolRoute, onBack: () -> Unit) {
    // 系统返回键：先关面板槽位（onBack 由设置页宿主清槽位），回到分组列表；
    // 分组列表层再返回交主壳 BackHandler 收口，面板不直接退壳。
    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        BasicText(
            text = route.title,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = route.summary,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
        )
        Spacer(Modifier.height(12.dp))
        when (route) {
            BackupToolRoute.SELECTOR -> SelectorPanel()
            BackupToolRoute.EXPORT_RANGE -> ExportRangePanel()
            BackupToolRoute.IMPORT_QUEUE -> ImportQueuePanel()
        }
        Spacer(Modifier.height(16.dp))
        InkButton(
            text = "返回",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.GHOST,
        )
    }
}

/** 备份项选择器面板：全选 / 反选 / 清空 / 单项切换，回读 core 选择快照与 canStart 判定。 */
@Composable
private fun SelectorPanel() {
    val bridge = remember { BackupSelectBridge() }
    var seeded by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(bridge.snapshot()) }
    var stage by remember { mutableStateOf(bridge.stage()) }

    fun refresh() {
        snapshot = bridge.snapshot()
        stage = bridge.stage()
    }

    if (!seeded) {
        InkEmptyState(message = "暂无备份条目源，载入示例后勾选", compact = true)
    } else {
        LedgerRow(
            "选中 / 总数",
            "${snapshot.selectedCount} / ${snapshot.totalCount}（可勾选 ${snapshot.selectableCount}）",
        )
        LedgerRow("可否开始", if (snapshot.canStart) "可开始" else snapshot.reason)
        LedgerRow("选中条目", snapshot.selectedIds.joinToString(", ").ifBlank { "—" })
        LedgerRow("状态", selectStageLabel(stage))
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("载入示例", modifier = Modifier.weight(1f)) {
            bridge.load(demoSelectorItems)
            seeded = true
            refresh()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.reset()
            seeded = false
            refresh()
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("全选", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.selectAll()
            refresh()
        }
        InkButton("反选", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.invert()
            refresh()
        }
        InkButton("清空", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.deselectAll()
            refresh()
        }
    }
}

/** 导出范围过滤面板：章节区间 + 勾选交集，回告命中条数、归一区间与首尾定位锚点。 */
@Composable
private fun ExportRangePanel() {
    val bridge = remember { ExportRangeBridge() }
    var seeded by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(bridge.result()) }
    var stage by remember { mutableStateOf(bridge.stage()) }
    var mark by remember { mutableStateOf(bridge.lastMark()) }
    var reason by remember { mutableStateOf(bridge.reason()) }

    fun refresh() {
        result = bridge.result()
        stage = bridge.stage()
        mark = bridge.lastMark()
        reason = bridge.reason()
    }

    if (!seeded) {
        InkEmptyState(message = "暂无划线条目，载入示例后按区间过滤", compact = true)
    } else {
        LedgerRow("命中条数", result.count.toString())
        LedgerRow("归一区间", "${result.fromChapter} .. ${result.toChapter}")
        LedgerRow("首条定位", result.first.locator.ifBlank { "—" })
        LedgerRow("末条定位", result.last.locator.ifBlank { "—" })
        LedgerRow("状态 / 标记", "${stage.name} / ${mark.name}")
        if (reason.isNotBlank()) LedgerRow("说明", reason, accent = true)
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("载入并解析", modifier = Modifier.weight(1f)) {
            bridge.resolve(demoRangeEntries, 0, 2, selectedOnly = false, selectedKeys = emptySet())
            seeded = true
            refresh()
        }
        InkButton("勾选交集", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            val keys = setOf(rangeKey(demoRangeEntries.first()))
            bridge.resolve(demoRangeEntries, 0, 2, selectedOnly = true, selectedKeys = keys)
            seeded = true
            refresh()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY) {
            bridge.reset()
            seeded = false
            refresh()
        }
    }
}

/** 导入队列槽位面板：多任务排队、单运行槽抢占与收口身份校验，回告队列快照。 */
@Composable
private fun ImportQueuePanel() {
    val bridge = remember { ImportQueueBridge() }
    var seeded by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(bridge.state()) }
    var stage by remember { mutableStateOf(bridge.stage()) }
    var mark by remember { mutableStateOf(bridge.lastMark()) }
    var hint by remember { mutableStateOf(bridge.lastHint()) }
    var reason by remember { mutableStateOf(bridge.reason()) }

    fun refresh() {
        state = bridge.state()
        stage = bridge.stage()
        mark = bridge.lastMark()
        hint = bridge.lastHint()
        reason = bridge.reason()
    }

    if (!seeded) {
        InkEmptyState(message = "导入队列为空，载入示例任务后查看槽位", compact = true)
    } else {
        LedgerRow("队列任务", state.tasks.joinToString { it.name }.ifBlank { "—" })
        LedgerRow("运行槽", state.runningId ?: "空闲")
        LedgerRow("完成 / 失败 / 重复", "${state.doneCount} / ${state.failCount} / ${state.dupCount}")
        LedgerRow("状态 / 标记", "${stage.name} / ${mark.name}")
        hint?.let { LedgerRow("提示码", it, accent = true) }
        reason?.let { LedgerRow("失败原因", it, accent = true) }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("入队示例", modifier = Modifier.weight(1f)) {
            bridge.enqueue(demoImportTasks)
            seeded = true
            refresh()
        }
        InkButton("启动 A", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.start("a")
            refresh()
        }
        InkButton("启动 B（抢占）", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.start("b")
            refresh()
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("收口完成", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            state.runningId?.let { bridge.finish(it) }
            refresh()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.reset()
            seeded = false
            refresh()
        }
    }
}

/** 选择器状态枚举人读标签；[SelectStage] 为封闭四态，全覆盖不留未知回落。 */
private fun selectStageLabel(stage: SelectStage): String = when (stage) {
    SelectStage.Ready -> "Ready"
    SelectStage.Degraded -> "Degraded"
    SelectStage.Empty -> "Empty"
    SelectStage.Failed -> "Failed"
}

/** 台账面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun LedgerRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
            ),
        )
    }
}

/** 选择器演示条目：`生字本` 不可勾选，用于门控 / 降级分支展示。 */
private val demoSelectorItems = listOf(
    SelectItem("bookshelf", "书库", true),
    SelectItem("progress", "阅读进度", true),
    SelectItem("notebook", "生字本", false),
    SelectItem("bookmark", "书签高亮", true),
)

/** 范围过滤演示划线：跨 0 / 2 / 4 章，首条为勾选交集演示锚点。 */
private val demoRangeEntries = listOf(
    RangeEntry("b1", 0, 10, 20, "摘录一"),
    RangeEntry("b1", 0, 12, 14, "摘录二"),
    RangeEntry("b2", 2, 9, 10, "摘录三"),
    RangeEntry("b1", 4, 30, 31, "摘录四"),
)

/** 导入队列演示任务；同路径判重 / 抢占 / 收口校验由 core 收口。 */
private val demoImportTasks = listOf(
    ImportTask("a", "/import/bookshelf.zip", "书库备份"),
    ImportTask("b", "/import/progress.zip", "进度备份"),
    ImportTask("c", "/import/bookmark.zip", "书签备份"),
)
