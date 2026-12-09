package io.legado.app.ui.autoTask

// F-73 冻结：本模块无具体规格，暂停扩写与新派单；须先出 ≥2 份候选规格→独立选型→再重做（审计 表四#10，C2 工具页·autoTask 域）

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import io.legado.app.ui.autoTask.ink.InkFindShell
import io.legado.app.ui.autoTask.ink.InkFindViewModel
import io.legado.app.ui.autoTask.ink.FoundBook
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ACache
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.sendToClip
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi

/**
 * 落文 · 自动任务管理宿主（Compose 自绘壳）。
 *
 * 类名与 Manifest 入口不变。主页是 N-021 零操作自动找书壳 [InkFindShell]；原手动
 * 建 / 编辑 / 调试 / 导入任务能力收进「高级」折叠区，由 [advancedOpen] 切到既有
 * [AutoTaskScreen] 管理页，老用户入口不删。
 *
 * 数据：找书壳归 [InkFindViewModel]；既有任务列表编排归 [AutoTaskListViewModel]。
 * 旧 XML / Binding / Adapter / SelectActionBar 全部移除。
 */
class AutoTaskActivity : FragmentActivity() {

    private val findViewModel: InkFindViewModel by viewModels()
    private val viewModel: AutoTaskListViewModel by viewModels()
    private val importRecordKey = "autoTaskRecordKey"

    private val importDoc = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { showImportDialog(it.toString()) }
    }

    private val exportDoc = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            toastOnUi(io.legado.app.R.string.export_success)
            sendToClip(uri.toString())
        }
    }

    private val editActivity = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { /* 列表由 Flow 自动回推，结果无需额外处理 */ }

    private val debugActivity = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var advancedOpen by remember { mutableStateOf(false) }

            if (!advancedOpen) {
                val findState = findViewModel.uiState.collectAsState().value
                InkFindShell(
                    state = findState,
                    onBack = { finish() },
                    onToggleMaster = findViewModel::toggleMaster,
                    onRunNow = findViewModel::runNow,
                    onOpenBook = ::openBookInfo,
                    onSetFrequency = findViewModel::setFrequency,
                    onSetSourceGroup = findViewModel::setSourceGroup,
                    onSetWifiOnly = findViewModel::setWifiOnly,
                    onSetAutoShelf = findViewModel::setAutoShelf,
                    onSetShelfLimit = findViewModel::setShelfLimit,
                    onSetKeyword = findViewModel::setKeyword,
                    onOpenAdvanced = { advancedOpen = true },
                )
            } else {
                val state = viewModel.uiState.collectAsState().value
                AutoTaskScreen(
                    state = state,
                    visibleRules = viewModel.visibleRules(),
                    onBack = { advancedOpen = false },
                    onQueryChange = viewModel::setQuery,
                    onToggleSelect = viewModel::toggleSelect,
                    onSelectAll = viewModel::selectAll,
                    onRevert = viewModel::revertSelection,
                    onToggleEnabled = viewModel::toggleEnabled,
                    onEdit = { editActivity.launch(AutoTaskEditActivity.intent(this, it.id)) },
                    onDebug = { debugActivity.launch(AutoTaskDebugActivity.intent(this, it.id)) },
                    onShowLog = viewModel::showLog,
                    onRequestDelete = viewModel::requestDelete,
                    onDismissConfirm = viewModel::dismissConfirm,
                    onExecuteDelete = viewModel::executeDelete,
                    onDeleteSelection = viewModel::deleteSelection,
                    onEnableSelection = viewModel::enableSelection,
                    onDisableSelection = viewModel::disableSelection,
                    onBatchCron = { cron ->
                        if (viewModel.applyBatchCron(cron)) viewModel.closeBatchCron()
                    },
                    onOpenBatchCron = viewModel::openBatchCron,
                    onCloseBatchCron = viewModel::closeBatchCron,
                    onExportSelection = { exportJson(viewModel.selectionJson()) },
                    onExportAll = { exportJson(viewModel.allJson()) },
                    onMove = viewModel::move,
                    onAdd = { editActivity.launch(AutoTaskEditActivity.intent(this, "")) },
                    onImportLocal = {
                        importDoc.launch {
                            mode = HandleFileContract.FILE
                            allowExtensions = arrayOf("txt", "json")
                        }
                    },
                    onOpenImportOnline = viewModel::openImportUrl,
                    onCloseImportUrl = viewModel::closeImportUrl,
                    onImportOnline = { source ->
                        viewModel.closeImportUrl()
                        if (source.isBlank()) toastOnUi(io.legado.app.R.string.wrong_format)
                        else showImportDialog(source)
                    },
                    onHelp = ::showHelp,
                    onRetry = viewModel::retry,
                    onDismissHelp = viewModel::dismissHelp,
                    onClearLog = viewModel::clearLog,
                    onDismissLog = viewModel::dismissLog,
                )
            }
        }
    }

    /** 点书卷进详情：详情页自身按 bookUrl 回搜 searchBooks / 书架，未入架也能打开。 */
    private fun openBookInfo(book: FoundBook) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
            putExtra("bookUrl", book.bookUrl)
        }
    }

    private fun exportJson(json: String) {
        if (json == "[]") return
        exportDoc.launch {
            mode = HandleFileContract.EXPORT
            fileData = HandleFileContract.FileData(
                "exportAutoTask.json",
                json.toByteArray(),
                "application/json",
            )
        }
    }

    private fun showImportDialog(source: String) {
        if (source.isAbsUrl()) {
            val cache = ACache.get(cacheDir = false)
            val urls = cache.getAsString(importRecordKey)?.splitNotBlank(",")?.toMutableList()
                ?: mutableListOf()
            if (!urls.contains(source)) {
                urls.add(0, source)
                cache.put(importRecordKey, urls.joinToString(","))
            }
        }
        ImportAutoTaskDialog(source).show(supportFragmentManager, "ImportAutoTaskDialog")
    }

    private fun showHelp() {
        runCatching {
            val md = assets.open("web/help/md/autoTaskHelp.md").readBytes().decodeToString()
            viewModel.showHelp(md)
        }.onFailure { viewModel.showHelp("帮助文档暂不可用") }
    }
}
