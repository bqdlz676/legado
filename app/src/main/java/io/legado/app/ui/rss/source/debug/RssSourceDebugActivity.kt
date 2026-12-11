package io.legado.app.ui.rss.source.debug

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.help.source.sortUrls
import io.legado.app.lib.dialogs.selector
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch

/**
 * RSS 源调试（落文 Compose 壳宿主）。
 *
 * 走 [BaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配。调试主控仍归 [RssSourceDebugModel]；日志流 / 三入口调试 / 分类长按选择 /
 * 源码弹窗原样保留。旧 RecyclerView + SearchView + 帮助面板由 Compose 列表 + 搜索行 +
 * 帮助面板替换。类名与 Manifest 入口保持不变。
 */
class RssSourceDebugActivity : VMBaseActivity<ViewBinding, RssSourceDebugModel>() {

    override val viewModel by viewModels<RssSourceDebugModel>()

    override val isComposeContentView = true

    private var query by mutableStateOf("")
    private var helpOpen by mutableStateOf(true)
    private val logs = mutableStateListOf<String>()
    private var loading by mutableStateOf(false)
    private var sortLabel by mutableStateOf("")
    private var sortKinds: List<Pair<String, String>> = emptyList()

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.initData(intent.getStringExtra("key")) {
            initHelpView()
        }
        viewModel.observe { state, msg ->
            lifecycleScope.launch {
                logs.add(msg)
                if (state == -1 || state == 1000) {
                    loading = false
                }
            }
        }
    }

    override fun renderCompose() {
        setContent {
            RssSourceDebugScreen(
                title = getString(R.string.debug_source),
                query = query,
                onQueryChange = { query = it },
                helpOpen = helpOpen,
                logs = logs,
                loading = loading,
                sortLabel = sortLabel,
                onSubmit = { startSearch(query.ifBlank { "我的" }) },
                onMy = { startSearch("我的") },
                onSystem = { startSearch("系统") },
                onSortClick = {
                    if (!sortLabel.startsWith("ERROR:")) startSearch(sortLabel)
                },
                onSortLongClick = ::pickSortKind,
                onContent = { if (query.isNotBlank()) startSearch(query) },
                onShowListSrc = { showDialogFragment(TextDialog("Html", viewModel.listSrc)) },
                onShowContentSrc = { showDialogFragment(TextDialog("Html", viewModel.contentSrc)) },
                onBack = { onBackPressedDispatcher.onBackPressed() },
            )
        }
    }

    private fun initHelpView() {
        lifecycleScope.launch(IO) {
            val kinds = viewModel.rssSource?.sortUrls()?.filter { it.second.isNotBlank() }
            sortKinds = kinds.orEmpty()
            kinds?.firstOrNull()?.let { first ->
                sortLabel = "${first.first}::${first.second}"
                if (first.first.startsWith("ERROR:")) {
                    logs.add("获取发现出错\n${first.second}")
                    helpOpen = false
                    query = ""
                }
            }
        }
    }

    private fun pickSortKind() {
        val kinds = sortKinds
        if (kinds.isEmpty()) return
        val titles = kinds.map { it.first }
        selector("选择分类", titles) { _, index ->
            val sort = kinds[index]
            sortLabel = "${sort.first}::${sort.second}"
            startSearch(sortLabel)
        }
    }

    private fun startSearch(key: String) {
        helpOpen = false
        logs.clear()
        viewModel.startDebug(
            key,
            start = {
                loading = true
            },
            error = { throwable: Throwable ->
                loading = false
                toastOnUi(throwable.localizedMessage ?: "调试失败")
            },
        )
    }
}
