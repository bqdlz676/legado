package io.legado.app.ui.config.backuptool

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.storage.Backup
import io.legado.app.help.storage.zipFileNameFor
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.config.settings.SettingPanelTopBar
import io.legado.app.ui.config.backuptool.bridge.AppBackupDataPort
import io.legado.app.ui.config.backuptool.bridge.BackupExportBridge
import io.legado.app.ui.config.backuptool.bridge.BackupImportBridge
import io.legado.app.ui.config.backuptool.bridge.BackupScopeBridge
import io.legado.app.ui.config.backuptool.state.BackupScopeGroup
import io.legado.app.ui.config.backuptool.state.ExportStage
import io.legado.app.ui.config.backuptool.state.ImportDecision
import io.legado.app.ui.config.backuptool.state.formatBackupBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File

/**
 * 备份与导入工具面板宿主：把设置页注册行（[BackupToolRoute]）分发到对应面板。
 *
 * 接线口径（X76 二期）：
 *  - 注册点在 B3 设置页「备份与云同步」分组；点击经 `openBackupTool(route)` 上交设置页宿主挂面板；
 *    本宿主不读偏好、不碰数据库；真实计数 / 预检经只读端口 [AppBackupDataPort] 读取。
 *  - 五分组范围勾选 → 导出计划切片；逐组进度与结果回显；导入预检（清单头 / 条目数 / 冲突）→
 *    覆盖 / 跳过 / 取消三选；导入失败收口原因与回滚口径。
 *  - 打包落盘与恢复落地仍调既有 `Backup` / `Restore` 公开入口；本层只做编排、进度与留痕，
 *    不重复实现压缩、序列化、恢复裁决规则。
 *  - 空态（无源 / 无包 / 预检失败）落兜底文案；失败 / 拒收态保留上次结果并显式回告 reason，不留白页。
 */
@Composable
fun BackupToolPanelHost(route: BackupToolRoute, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // H-4：面板内容包纵向滚动容器，分组勾选 / 预检清单在短屏、大字档下不被裁切。
            .verticalScroll(rememberScrollState()),
    ) {
        // H-1 / H-16：顶栏返回锚点 + 标题 / 副标题走组件 token 槽，不写裸字号。
        SettingPanelTopBar(title = route.title, onBack = onBack, subtitle = route.summary)
        Spacer(Modifier.height(12.dp))
        when (route) {
            BackupToolRoute.SELECTOR -> ScopeSelectPanel()
            BackupToolRoute.EXPORT_RANGE -> ExportProgressPanel()
            BackupToolRoute.IMPORT_QUEUE -> ImportPrecheckPanel()
        }
    }
}

/**
 * 范围选择面板：五分组勾选，回读勾选快照与真实条目计数；选中组映射到写侧内容键与落包文件。
 */
@Composable
private fun ScopeSelectPanel() {
    val bridge = remember { BackupScopeBridge() }
    val port = remember { AppBackupDataPort() }
    var counts by remember { mutableStateOf<Map<BackupScopeGroup, Int>>(emptyMap()) }
    var selection by remember { mutableStateOf(bridge.snapshot()) }

    LaunchedEffect(Unit) {
        counts = withContext(Dispatchers.IO) { port.scopeCounts() }
    }

    fun refresh() {
        selection = bridge.snapshot()
    }

    BackupScopeGroup.entries.forEach { group ->
        ScopeRow(
            group = group,
            checked = selection.checked[group] == true,
            count = counts[group],
            onToggle = { bridge.toggle(group); refresh() },
        )
    }

    Spacer(Modifier.height(12.dp))
    LedgerRow("已选分组", "${selection.selectedCount} / ${BackupScopeGroup.entries.size}")
    LedgerRow("映射内容键", selection.selectedContentKeys().joinToString(", ").ifBlank { "—" })
    LedgerRow("落包文件", selection.selectedFiles().joinToString(", ").ifBlank { "—" })
    LedgerRow("可否开始", if (selection.canStart) "可开始" else selection.reason)

    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("全选", modifier = Modifier.weight(1f)) { bridge.selectAll(); refresh() }
        InkButton("反选", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.invert(); refresh()
        }
        InkButton("清空", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.deselectAll(); refresh()
        }
    }
}

/** 单个分组勾选行：左标题 + 落包文件，右真实条数与勾选态按钮。 */
@Composable
private fun ScopeRow(
    group: BackupScopeGroup,
    checked: Boolean,
    count: Int?,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(group.label, style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp))
            BasicText(
                group.backupFiles.joinToString(", "),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            BasicText(
                count?.let { "$it 条" } ?: "—",
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
            )
        }
        // H-17：勾选态用自绘方框 + 对勾控件表达，不再依赖 ☑/☐ 字符字形（跨字体渲染不稳）。
        DialogCheckRow(
            label = "",
            checked = checked,
            onCheckedChange = { onToggle() },
        )
    }
}

/**
 * 导出进度与结果面板：逐组推进进度，完成回显文件名 / 体积 / 条目数；失败收口原因。
 */
@Composable
private fun ExportProgressPanel() {
    val scopeBridge = remember { BackupScopeBridge() }
    val port = remember { AppBackupDataPort() }
    val exportBridge = remember { BackupExportBridge() }
    val scope = rememberCoroutineScope()

    var counts by remember { mutableStateOf<Map<BackupScopeGroup, Int>>(emptyMap()) }
    var stage by remember { mutableStateOf<ExportStage>(ExportStage.Idle) }
    // H-13：导出在途闸；协程未结束前拒收重复触发，避免连点并发打包 / 重复导出。
    var exporting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        counts = withContext(Dispatchers.IO) { port.scopeCounts() }
    }

    fun runExport() {
        if (!scopeBridge.canStart() || exporting) return
        exporting = true
        exportBridge.begin(scopeBridge.snapshot().selectedGroups)
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val liveCounts = port.scopeCounts()
                    scopeBridge.snapshot().selectedGroups.forEach { group ->
                        exportBridge.markRunning(group)
                        exportBridge.markDone(group, liveCounts[group] ?: 0)
                    }
                    // 打包落盘走既有公开入口；本面板不另写压缩 / 序列化分支。
                    Backup.backupLocked(appCtx, AppConfig.backupPath, false)
                    val produced = File(Backup.zipFilePath)
                    val fileName = zipFileNameFor(System.currentTimeMillis(), AppConfig.webDavDeviceName)
                    ExportOutcome(
                        fileName = fileName,
                        totalBytes = if (produced.isFile) produced.length() else 0L,
                        entryCount = liveCounts.values.sum(),
                    )
                }
            }
            outcome.onSuccess { record ->
                exportBridge.finish(record.fileName, record.totalBytes, record.entryCount)
            }.onFailure { error ->
                exportBridge.fail(error.localizedMessage ?: error.javaClass.simpleName)
            }
            stage = exportBridge.snapshot()
            exporting = false
        }
    }

    exportBridge.progresses().forEach { progress ->
        LedgerRow(
            progress.group.label,
            "${progress.stage.name} · ${progress.entryCount} 条",
        )
    }

    Spacer(Modifier.height(12.dp))
    when (val current = stage) {
        is ExportStage.Idle -> InkEmptyState(message = "勾选范围后开始导出", compact = true)
        is ExportStage.Running -> LedgerRow("进度", "${current.stageLabel} · ${current.percent}%")
        is ExportStage.Done -> {
            val record = current.record
            LedgerRow("产物文件名", record.fileName)
            LedgerRow("产物体积", formatBackupBytes(record.totalBytes))
            LedgerRow("条目总数", record.entryCount.toString())
            record.perGroup.forEach { group ->
                LedgerRow(group.group.label, "${group.entryCount} 条")
            }
        }
        is ExportStage.Failed -> LedgerRow("导出失败", current.message, accent = true)
    }

    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // H-13：在途期间按钮置灰并挂加载态，结果回显前不可再次触发导出。
        InkButton(
            "开始导出",
            enabled = scopeBridge.canStart() && !exporting,
            loading = exporting,
            onClick = { runExport() },
        )
    }
}

/** 导出结果内部回执：文件名 / 体积 / 条目数，供完成态回显。 */
private data class ExportOutcome(
    val fileName: String,
    val totalBytes: Long,
    val entryCount: Int,
)

/**
 * 导入预检与兜底面板：读真实包头 / 版本与条目 / 冲突清单；覆盖 / 跳过 / 取消三选；
 * 中断失败回显原因与回滚口径。
 */
@Composable
private fun ImportPrecheckPanel() {
    val bridge = remember { BackupImportBridge() }
    val port = remember { AppBackupDataPort() }
    val scope = rememberCoroutineScope()

    var precheck by remember { mutableStateOf(bridge.precheck()) }
    var decision by remember { mutableStateOf(bridge.decision()) }
    var fallback by remember { mutableStateOf(bridge.snapshot()) }
    var inspecting by remember { mutableStateOf(false) }

    fun runPrecheck() {
        if (inspecting) return
        inspecting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                port.inspectBackup(candidateBackupFile())
            }
            bridge.loadPrecheck(result)
            precheck = bridge.precheck()
            inspecting = false
        }
    }

    // 参数名避开本地状态变量 decision：this. 不能引用局部委托属性，直接回填状态。
    fun choose(choice: ImportDecision) {
        bridge.choose(choice)
        decision = bridge.decision()
    }

    val result = precheck
    if (result == null) {
        Spacer(Modifier.height(8.dp))
        InkEmptyState(
            message = if (inspecting) "正在预检备份包…" else "未选择备份包；预检后列出条目数与冲突项",
            compact = true,
        )
    } else {
        Spacer(Modifier.height(8.dp))
        LedgerRow("备份包", result.header?.sourceName ?: "本地备份包")
        LedgerRow(
            "版本信息",
            result.header?.let { "v${it.version} · ${it.appVersion}" } ?: result.versionNote.orEmpty(),
        )
        LedgerRow("条目总数", result.totalEntries.toString())
        LedgerRow(
            "分类计数",
            result.byCategory.entries.joinToString { "${it.key.name}=${it.value}" }.ifBlank { "—" },
        )
        if (result.conflicts.isNotEmpty()) {
            LedgerRow("冲突项", "${result.conflicts.size} 条", accent = true)
            result.conflicts.take(8).forEach { conflict ->
                LedgerRow("· ${conflict.entity}", conflict.note, accent = true)
            }
        }
        if (result.missing.isNotEmpty()) LedgerRow("缺失项", result.missing.joinToString(", "))
        if (result.corrupt.isNotEmpty()) LedgerRow("损坏项", result.corrupt.joinToString(", "))
    }

    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton(
            "预检备份包",
            variant = InkButtonVariant.SECONDARY,
            enabled = !inspecting,
            loading = inspecting,
            onClick = { runPrecheck() },
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkButton("覆盖写入", enabled = result != null, onClick = { choose(ImportDecision.OVERWRITE) })
        InkButton("跳过冲突", variant = InkButtonVariant.SECONDARY, enabled = result != null, onClick = { choose(ImportDecision.SKIP) })
        InkButton("取消", variant = InkButtonVariant.GHOST, onClick = { choose(ImportDecision.CANCEL) })
    }

    decision?.let { LedgerRow("当前决策", it.name) }

    fallback.failure?.let { failure ->
        Spacer(Modifier.height(12.dp))
        LedgerRow("导入失败", failure.reason, accent = true)
        LedgerRow("回滚标记", failure.rollbackMark, accent = true)
        if (failure.rolledBack.isNotEmpty()) {
            LedgerRow("已回滚", failure.rolledBack.joinToString(", "))
        }
        if (failure.pendingManual.isNotEmpty()) {
            LedgerRow("待人工核对", failure.pendingManual.joinToString(", "), accent = true)
        }
        LedgerRow("原数据", failure.preservedNote)
    }
}

/** 候选备份包：既有工作暂存包；面板无文件选择入口时回落此路径（文件选择接线见回执未接通项）。 */
private fun candidateBackupFile(): File = File(Backup.zipFilePath)

/** 台账面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun LedgerRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp))
        BasicText(
            value,
            style = TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
            ),
        )
    }
}
