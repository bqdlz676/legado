package io.legado.app.ui.rss.article

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.base.VMBaseFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.ui.rss.read.ReadRss
// 新壳位于 article.ink 子包（时间轴 Compose 壳），非 rss.ink 工具包
import io.legado.app.ui.rss.article.ink.RssTimelineShell
import io.legado.app.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 文章列表（落文 Compose 时间轴壳宿主）。
 *
 * 拉取 / 入库链路原样保留：仍由 [RssArticlesViewModel.loadArticles] 经 `Rss.getArticles`
 * 解析并写入 [appDb.rssArticleDao]，DB 流回填 Compose 时间轴；本类只替换旧 RecyclerView
 * 与多版式适配器，不再按 articleStyle 切网格 / 瀑布流。
 *
 * 旧 XML 布局已不 inflate：onCreateView 直接挂 ComposeView，基类构造传 0 占位（对齐 InkShelfFragment 口径）。
 */
class RssArticlesFragment() : VMBaseFragment<RssArticlesViewModel>(0) {

    constructor(sortName: String, sortUrl: String, searchKey: String?) : this() {
        arguments = Bundle().apply {
            putString("sortName", sortName)
            putString("sortUrl", sortUrl)
            putString("searchKey", searchKey)
        }
    }

    private val activityViewModel by activityViewModels<RssSortViewModel>()
    override val viewModel by viewModels<RssArticlesViewModel>()

    private val articlesState = mutableStateListOf<RssArticle>()
    private var errorState by mutableStateOf<String?>(null)
    private var offline by mutableStateOf(false)
    private var loading by mutableStateOf(false)

    private var articlesFlowJob: Job? = null
    private var fullRefresh = true

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val composeView = ComposeView(requireContext())
        composeView.setContent {
            RssTimelineShell(
                articles = articlesState,
                loading = loading,
                errorMessage = errorState,
                offline = offline,
                sourceName = activityViewModel.sourceName,
                onRead = { article -> readRss(article) },
                onRetry = { loadArticles() },
            )
        }
        return composeView
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        viewModel.init(arguments)
        initData()
        // 预加载 / 首屏刷新口径与旧版一致：预载源直接拉取，否则可见时触发一次刷新。
        if (activityViewModel.rssSource?.preload == true) {
            loadArticles()
        } else {
            viewLifecycleOwner.lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    loadArticles()
                    this@launch.cancel()
                }
            }
        }
    }

    private fun initData() {
        val rssUrl = activityViewModel.url ?: return
        articlesFlowJob?.cancel()
        articlesFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.rssArticleDao.flowByOriginSort(rssUrl, viewModel.sortName)
                .catch {
                    AppLog.put("订阅文章界面获取数据失败\n${it.localizedMessage}", it)
                }.flowOn(IO).collect { newList ->
                    if (!fullRefresh || newList.isEmpty()) {
                        articlesState.clear()
                        articlesState.addAll(newList)
                    } else {
                        articlesState.clear()
                        articlesState.addAll(newList)
                    }
                }
        }
    }

    private fun loadArticles(): Boolean {
        // 离线判断接既有 NetworkUtils：断网时不发网络请求，缓存条目仍由 DAO 流回填，壳层以顶部离线轻提示呈现。
        offline = !NetworkUtils.isAvailable()
        val rssSource = activityViewModel.rssSource ?: return false
        if (offline) return true
        if (!viewModel.loadArticles(rssSource)) return false
        fullRefresh = true
        loading = true
        return true
    }

    override fun observeLiveBus() {
        viewModel.loadResultLiveData.observe(viewLifecycleOwner) { result ->
            if (!viewModel.isLatestResult(result)) return@observe
            loading = false
            when (result) {
                is RssArticlesLoadResult.Success -> errorState = null
                is RssArticlesLoadResult.Error -> {
                    errorState = result.message
                    AppLog.put("rss获取内容失败", Throwable(result.message))
                }
            }
        }
    }

    private fun readRss(rssArticle: RssArticle) {
        fullRefresh = false // 阅读会触发数据库更新，回填走整表替换口径
        ReadRss.readRss(this, rssArticle, activityViewModel.rssSource)
    }
}
