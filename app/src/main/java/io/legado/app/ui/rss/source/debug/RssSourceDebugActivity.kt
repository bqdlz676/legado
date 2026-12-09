package io.legado.app.ui.rss.source.debug

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.ui.rss.source.debug.ink.RssSourceDebugShell
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi

/**
 * 订阅源调试（落文 Compose 日志面板壳宿主）。
 *
 * 调试通道占用、规则执行、响应解析仍走 [RssSourceDebugModel]；本类只把旧日志 RecyclerView
 * 与帮助面板换成 Compose 等宽日志流。原始 HTML / 正文源仍以 TextDialog 弹窗查看。
 */
class RssSourceDebugActivity : AppCompatActivity() {

    private val viewModel by viewModels<RssSourceDebugModel>()

    private val logsState = mutableStateListOf<String>()
    private var loading by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.initData(intent.getStringExtra("key")) {
            // 帮助面板初始化完成；分类选择沿用旧 sortUrls 逻辑，壳内不重算。
        }
        viewModel.observe { state, msg ->
            lifecycleScope.launch {
                logsState.add(msg)
                if (state == -1 || state == 1000) loading = false
            }
        }
        setContent {
            RssSourceDebugShell(
                sourceName = viewModel.rssSource?.sourceName,
                logs = logsState,
                loading = loading,
                onStartSearch = ::startDebug,
                onShowListSrc = { showDialogFragment(TextDialog("Html", viewModel.listSrc)) },
                onShowContentSrc = { showDialogFragment(TextDialog("Html", viewModel.contentSrc)) },
                onBack = { finish() },
            )
        }
    }

    private fun startDebug(key: String) {
        logsState.clear()
        viewModel.startDebug(
            key,
            start = { loading = true },
            error = { throwable: Throwable ->
                loading = false
                toastOnUi(throwable.localizedMessage ?: "调试失败")
            },
        )
    }
}
