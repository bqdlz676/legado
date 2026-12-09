package io.legado.app.ui.rss.source.manage

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.databinding.ActivityRssSourceBinding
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
import io.legado.app.utils.viewbindingdelegate.viewBinding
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
 * 源数据 / 启停 / 置顶 / 删除 / 分组写入仍走 [RssSourceViewModel] 与 `rssSourceDao`；
 * 导入（本地 / 在线 / 二维码）、分组管理、导入默认源的入口与回调原样保留。批量多选、拖拽
 * 排序、导出分享等进阶动作沿用旧控制器，本轮 Compose 壳未复制其选择态（见交付报告）。
 */
class RssSourceActivity : VMBaseActivity<ActivityRssSourceBinding, RssSourceViewModel>() {

    override val binding by viewBinding(ActivityRssSourceBinding::inflate)
    override val viewModel by viewModels<RssSourceViewModel>()

    private val sourcesState = mutableStateListOf<RssSource>()
    private var errorState by mutableStateOf<String?>(null)
    private var offline by mutableStateOf(false)
    private var loading by mutableStateOf(false)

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
                onImportQr = { qrCodeResult.launch() },
                onGroupManage = { showDialogFragment<GroupManageDialog>() },
                onImportDefault = { viewModel.importDefault() },
                onEdit = { source ->
                    startActivity<RssSourceEditActivity> { putExtra("sourceUrl", source.sourceUrl) }
                },
                onToggleEnable = { source -> viewModel.enable(source.sourceUrl, !source.enabled) },
                onTop = { source -> viewModel.topSource(source) },
                onDelete = { source -> delSourceDialog(source) },
                onRetry = { upSourceFlow() },
                onQueryChange = { upSourceFlow(it) },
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
}
