package io.legado.app.ui.rss.source.manage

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
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.rss.source.manage.ink.RssSourceManageShell
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.isAbsUrl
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
 * 导入默认源的入口与回调原样保留。批量多选、导出分享等进阶动作沿用旧控制器，本轮 Compose
 * 壳未复制其选择态（见交付报告）。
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

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        upSourceFlow()
    }

    override fun renderCompose() {
        setContent {
            RssSourceManageShell(
                sources = sourcesState,
                loading = loading,
                errorMessage = errorState,
                offline = offline,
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
