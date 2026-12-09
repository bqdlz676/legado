package io.legado.app.ui.rss.read

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.observe
// by mutableStateOf 委托需要 Compose runtime 的 getValue/setValue 扩展
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.ui.rss.read.ink.RssReaderShell
import io.legado.app.ui.rss.ink.stripHtmlToText
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.launch

/**
 * RSS 阅读界面（落文 Compose 竖排壳宿主）。
 *
 * 抓取 / 解析 / 入库链路原样保留：正文解析仍走 [ReadRssViewModel]（`Rss.getContent` /
 * 起始 HTML / 地址分流），收藏 / 取消收藏仍写 `rssStarDao`。本类只把旧 WebView 视图换成
 * 复用竖排分页引擎的 Compose 壳；旧 WebView 池、JS 注入、图片 / 视频渲染等视图控制器
 * 代码不再挂载，相关能力沿用旧路由（见交付报告“遗留未接线点”）。
 *
 * 正文喂入：ViewModel 把规则正文 / 起始 HTML 发到 content / html LiveData，宿主剥成纯文本
 * 后直接喂竖排引擎；壳内不另建排版引擎，也不读写全局 ReadBook 单例。
 */
class ReadRssActivity : AppCompatActivity() {

    private val viewModel by viewModels<ReadRssViewModel>()

    // 离线态要在 retry() 里改写，放类级；onCreate 里的局部委托无法跨函数共享
    private var offline by androidx.compose.runtime.mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var title by androidx.compose.runtime.mutableStateOf("")
        var bodyRaw by androidx.compose.runtime.mutableStateOf("")
        var errorMessage by androidx.compose.runtime.mutableStateOf<String?>(null)
        var starred by androidx.compose.runtime.mutableStateOf(false)
        var loading by androidx.compose.runtime.mutableStateOf(true)

        // 标题 / 收藏态 / 正文 / 起始 HTML / 地址观察：沿用旧 LiveData 通道，壳层只取派生态。
        viewModel.upTitleData.observe(this) { title = it }
        viewModel.upStarMenuData.observe(this) { starred = viewModel.rssStar != null }
        viewModel.contentLiveData.observe(this) { body ->
            loading = false
            if (body.startsWith("加载正文失败")) {
                errorMessage = body
            } else {
                errorMessage = null
                bodyRaw = body
            }
        }
        viewModel.htmlLiveData.observe(this) { html ->
            loading = false
            errorMessage = null
            if (bodyRaw.isBlank()) bodyRaw = html
        }
        viewModel.urlLiveData.observe(this) { loading = false }

        lifecycleScope.launch {
            offline = !NetworkUtils.isAvailable()
            viewModel.initData(intent)
        }

        setContent {
            RssReaderShell(
                title = title,
                bodyText = stripHtmlToText(bodyRaw),
                loading = loading,
                errorMessage = errorMessage,
                offline = offline,
                starred = starred,
                onFavorite = { viewModel.favorite() },
                onOpenBrowser = { openInBrowser() },
                onRetry = { retry() },
                onBack = { finish() },
            )
        }
    }

    /** 重试：有正文缓存先刷新规则正文；无文章则按 intent 重新解析。 */
    private fun retry() {
        offline = !NetworkUtils.isAvailable()
        viewModel.refresh {
            viewModel.initData(intent)
        }
    }

    /** 浏览器兜底：取文章链接 / 源地址交系统浏览器；无地址给轻提示。 */
    private fun openInBrowser() {
        val url = viewModel.rssArticle?.link?.takeIf { it.isNotBlank() }
            ?: viewModel.origin.orEmpty()
        if (url.startsWith("http", true)) {
            openUrl(url)
        } else {
            toastOnUi(R.string.null_url)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.initData(intent)
    }

    companion object {
        fun start(
            context: Context,
            singleTop: Boolean,
            origin: String,
            title: String? = null,
            url: String? = null,
            startHtml: String? = null,
        ) {
            context.startActivity<ReadRssActivity> {
                putExtra("origin", origin)
                putExtra("title", title)
                putExtra("openUrl", url)
                putExtra("startHtml", startHtml)
                if (singleTop) {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            }
        }

        /** 知晓 rssArticle 的打开 */
        fun start(context: Context, origin: String, title: String?, link: String, sort: String) {
            context.startActivity<ReadRssActivity> {
                putExtra("origin", origin)
                putExtra("title", title)
                putExtra("link", link)
                putExtra("sort", sort)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP) //栈顶复用
            }
        }
    }
}
