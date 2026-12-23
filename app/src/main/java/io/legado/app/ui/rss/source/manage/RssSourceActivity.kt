package io.legado.app.ui.rss.source.manage

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.SourceSharePassphrase
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.sourceSharePassphraseButton
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.rss.source.manage.ink.RssSourceManageShell
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.dpToPx
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 订阅源管理（落文 Compose 壳宿主）。
 *
 * 走 [BaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配，不再挂 ViewBinding。源数据 / 启停 / 置顶 / 置底 / 排序移动 / 删除 /
 * 分组写入仍走 [RssSourceViewModel] 与 `rssSourceDao`；导入（本地 / 在线 / 二维码）、分组管理、
 * 导入默认源的入口与回调原样保留。批量多选选择态由 [SelectionState] 持有，批量启停 / 分组 /
 * 置顶置底 / 导出 / 分享 / 区间补齐 / 删除接既有 VM 方法，确认口径逐条对齐旧宿主。
 */
class RssSourceActivity : BaseActivity<ViewBinding>() {

    override val isComposeContentView = true

    private val viewModel by viewModels<RssSourceViewModel>()

    private val sourcesState = mutableStateListOf<RssSource>()
    private var errorState by mutableStateOf<String?>(null)
    private var offline by mutableStateOf(false)
    private var loading by mutableStateOf(false)

    /** 当前搜索过滤词：等价旧 SearchView.query，刷新 / 排序落盘后回流同一过滤条件。 */
    private var lastQuery: String? = null

    /** 批量多选选择态：稳定键 `sourceUrl`，与列表过滤解耦；桥件口径同书架管理屏。 */
    private val selectionState = SelectionState<RssSource>(keyOf = { it.sourceUrl })

    /** 分组名快照：加组 / 移组对话框的自动补全候选，等价旧 `groups` 集合。 */
    private val groupList = mutableStateListOf<String>()

    /** 当前选中源（按可见列表解析选中键）；空选时批量动作禁用。 */
    private val selection: List<RssSource>
        get() = selectionState.selectedOf(sourcesState)

    private var sourceFlowJob: Job? = null

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportRssSourceDialog(it))
    }
    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportRssSourceDialog(uri.toString()))
        }
    }

    /** 导出所选：落盘后拉起系统文件选择器；回传 URI 弹导出成功框，远程链接附口令按钮，路径入剪贴板。 */
    private val exportResult = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            val url = uri.toString()
            alert(R.string.export_success) {
                if (url.isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                    sourceSharePassphraseButton(
                        layoutInflater,
                        url,
                        SourceSharePassphrase.Type.RSS_SOURCE,
                    )
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(url)
                }
                customView { alertBinding.root }
                okButton {
                    sendToClip(url)
                }
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        upSourceFlow()
        lifecycleScope.launch {
            appDb.rssSourceDao.flowGroups().conflate().collect { list ->
                groupList.clear()
                groupList.addAll(list)
            }
        }
    }

    override fun renderCompose() {
        setContent {
            RssSourceManageShell(
                sources = sourcesState,
                loading = loading,
                errorMessage = errorState,
                offline = offline,
                selection = selectionState,
                mainSelectionAction = SelectionAction(
                    id = R.id.menu_del_selection,
                    label = getString(R.string.delete),
                    danger = true,
                    onClick = { delSelectionDialog() },
                ),
                selectionActions = buildSelectionActions(),
                onToggleSelect = { selectionState.toggle(it) },
                onAdd = { startActivity<RssSourceEditActivity>() },
                onImportLocal = {
                    importDoc.launch {
                        mode = HandleFileContract.FILE
                        allowExtensions = arrayOf("txt", "json")
                    }
                },
                onImportOnline = { showImportDialog() },
                onImportQr = { qrCodeResult.launch(null) },
                onGroupManage = { showDialogFragment<GroupManageDialog>() },
                onImportDefault = { viewModel.importDefault() },
                onEdit = { source ->
                    startActivity<RssSourceEditActivity> { putExtra("sourceUrl", source.sourceUrl) }
                },
                onToggleEnable = { source -> viewModel.enable(source.sourceUrl, !source.enabled) },
                onTop = { source -> viewModel.topSource(source) },
                onBottom = { source -> viewModel.bottomSource(source) },
                onMove = { source, up -> moveSource(source, up) },
                onDelete = { source -> delSourceDialog(source) },
                onReload = { upSourceFlow(lastQuery) },
                onRetry = { upSourceFlow(lastQuery) },
                onQueryChange = { lastQuery = it; upSourceFlow(it) },
            )
        }
    }

    private fun upSourceFlow(searchKey: String? = null) {
        offline = !NetworkUtils.isAvailable()
        sourceFlowJob?.cancel()
        sourceFlowJob = lifecycleScope.launch {
            val flow = when {
                searchKey.isNullOrBlank() -> appDb.rssSourceDao.flowAll()
                searchKey == getString(R.string.enabled) -> appDb.rssSourceDao.flowEnabled()
                searchKey == getString(R.string.disabled) -> appDb.rssSourceDao.flowDisabled()
                searchKey == getString(R.string.need_login) -> appDb.rssSourceDao.flowLogin()
                searchKey == getString(R.string.no_group) -> appDb.rssSourceDao.flowNoGroup()
                searchKey.startsWith("group:") -> appDb.rssSourceDao.flowGroupSearch(searchKey.substringAfter("group:"))
                else -> appDb.rssSourceDao.flowSearch(searchKey)
            }
            flow.catch {
                errorState = it.localizedMessage
                AppLog.put("订阅源管理界面更新数据出错", it)
            }.flowOn(IO).conflate().collect { list ->
                errorState = null
                sourcesState.clear()
                sourcesState.addAll(list)
                delay(100)
            }
        }
    }

    private fun delSourceDialog(source: RssSource) {
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n" + source.sourceName)
            yesButton { viewModel.del(source) }
            noButton()
        }
    }

    /** 批量动作条次级动作：空选一律禁用，点击链路全部落到既有 VM 方法，不自造 DAO / VM。 */
    private fun buildSelectionActions(): List<SelectionAction> {
        val hasSelection = selection.isNotEmpty()
        return listOf(
            SelectionAction(R.id.menu_enable_selection, getString(R.string.enable_selection), enabled = hasSelection) {
                viewModel.enableSelection(selection)
            },
            SelectionAction(R.id.menu_disable_selection, getString(R.string.disable_selection), enabled = hasSelection) {
                viewModel.disableSelection(selection)
            },
            SelectionAction(R.id.menu_add_group, getString(R.string.add_group), enabled = hasSelection) {
                showAddGroupDialog()
            },
            SelectionAction(R.id.menu_remove_group, getString(R.string.remove_group), enabled = hasSelection) {
                showRemoveGroupDialog()
            },
            SelectionAction(R.id.menu_top_sel, getString(R.string.selection_to_top), enabled = hasSelection) {
                viewModel.topSource(*selection.toTypedArray())
            },
            SelectionAction(R.id.menu_bottom_sel, getString(R.string.selection_to_bottom), enabled = hasSelection) {
                viewModel.bottomSource(*selection.toTypedArray())
            },
            SelectionAction(R.id.menu_export_selection, getString(R.string.export_selection), enabled = hasSelection) {
                exportSelection()
            },
            SelectionAction(R.id.menu_share_source, getString(R.string.share_selected_source), enabled = hasSelection) {
                shareSelection()
            },
            SelectionAction(R.id.menu_check_selected_interval, getString(R.string.check_selected_interval), enabled = hasSelection) {
                selectionState.intervalFill(sourcesState)
            },
        )
    }

    /** 批量删除：旧版动作条主按钮走二次确认（提醒 + 是否确认删除？），确认后交 VM 删除所选并清空选择。 */
    private fun delSelectionDialog() {
        if (selection.isEmpty()) return
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del))
            yesButton {
                viewModel.del(*selection.toTypedArray())
                selectionState.clear()
            }
            noButton()
        }
    }

    /** 批量加组：旧版弹分组名输入框（候选来自既有分组流），确认后写入；空组名不落库。 */
    @SuppressLint("InflateParams")
    private fun showAddGroupDialog() {
        if (selection.isEmpty()) return
        alert(titleResource = R.string.add_group) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.setHint(R.string.group_name)
                editView.setFilterValues(groupList.toList())
                editView.dropDownHeight = 180.dpToPx()
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let { group ->
                    if (group.isNotEmpty()) {
                        viewModel.selectionAddToGroups(selection, group)
                    }
                }
            }
            cancelButton()
        }
    }

    /** 批量移组：旧版弹分组名输入框，确认后从所选源移除该分组；空组名不落库。 */
    @SuppressLint("InflateParams")
    private fun showRemoveGroupDialog() {
        if (selection.isEmpty()) return
        alert(titleResource = R.string.remove_group) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.setHint(R.string.group_name)
                editView.setFilterValues(groupList.toList())
                editView.dropDownHeight = 180.dpToPx()
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let { group ->
                    if (group.isNotEmpty()) {
                        viewModel.selectionRemoveFromGroups(selection, group)
                    }
                }
            }
            cancelButton()
        }
    }

    /** 导出所选：VM 落盘 JSON 后拉起系统导出契约；无二次确认（同旧版导出动作）。 */
    private fun exportSelection() {
        if (selection.isEmpty()) return
        viewModel.saveToFile(selection) { file, name ->
            exportResult.launch {
                mode = HandleFileContract.EXPORT
                fileData = HandleFileContract.FileData(name, file, "application/json")
            }
        }
    }

    /** 分享所选：VM 落盘 JSON 后走系统分享；无二次确认（同旧版分享动作）。 */
    private fun shareSelection() {
        if (selection.isEmpty()) return
        viewModel.saveToFile(selection) { file, _ -> share(file) }
    }

    /** 在线导入：保留旧 Alert 输入 URL 逻辑，校验后拉起导入对话框。 */
    private fun showImportDialog() {
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater)
        alert(titleResource = R.string.import_on_line) {
            alertBinding.editView.hint = "url"
            customView { alertBinding.root }
            okButton {
                val text = alertBinding.editView.text?.toString()
                if (!text.isNullOrBlank() && text.isAbsUrl()) {
                    showDialogFragment(ImportRssSourceDialog(text))
                }
            }
            cancelButton()
        }
    }

    /** 当前可见源只读快照（测试 / 外接件等价组合事实入口，不回写适配器内部态）。 */
    fun sourcesSnapshot(): List<RssSource> = sourcesState.toList()

    /** 搜索框提交：等价旧 SearchView.setQuery(key, false) 触发的分组 / 关键字过滤。 */
    fun submitQuery(key: String) {
        upSourceFlow(key)
    }

    /** 行内启停：等价旧行开关回调，按入参显式落库启停态。 */
    fun setSourceEnabled(sourceUrl: String, enabled: Boolean) {
        viewModel.enable(sourceUrl, enabled)
    }

    /**
     * 上移 / 下移一格：承接旧 `RssSourceAdapter.CallBack.move`（拖拽落盘后回调）。
     * 邻居在当前可见快照里取；落库交 [RssSourceViewModel.move] 事务内按相对位置重写
     * `customOrder`，`onFinally` 回流当前搜索过滤（等价旧拖拽结束后的 `reload()`）。
     * 无邻居（已在顶 / 底）时直接收口，不发起空移动。
     */
    private fun moveSource(source: RssSource, up: Boolean) {
        val index = sourcesState.indexOfFirst { it.sourceUrl == source.sourceUrl }
        if (index < 0) return
        val neighborIndex = if (up) index - 1 else index + 1
        val neighbor = sourcesState.getOrNull(neighborIndex) ?: return
        viewModel.move(source.sourceUrl, neighbor.sourceUrl, after = !up) {
            upSourceFlow(lastQuery)
        }
    }
}
