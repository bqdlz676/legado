@file:Suppress("DEPRECATION")

package io.legado.app.ui.rss.article

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.sortUrls
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.article.ink.RssSortShell
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.utils.GSONStrict
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * RSS 源分组排序 + 文章列表（落文 Compose 壳宿主，类名与 Manifest 入口不变）。
 *
 * 旧实现：`ActivityRssArtivlesBinding` 视图链 + ViewPager 碎片分页；本宿主改为 Compose 壳，
 * 排序项标签来自源配置（`sortUrl` / `sortUrls()` 缓存），文章列表由 DAO 流喂入，分页拉取
 * 沿用 [RssArticlesViewModel] 的刷新 / 翻页状态机。排序配置、已读标记、收藏标注、记录写入
 * 链路与旧实现逐条对齐（见交付回执功能保全对照表）。
 */
class RssSortActivity : VMBaseActivity<ViewBinding, RssSortViewModel>(), VariableDialog.Callback {

    override val isComposeContentView = true
    override val viewModel by viewModels<RssSortViewModel>()
    private val articlesVM by viewModels<RssArticlesViewModel>()

    private val sortList = mutableStateListOf<Pair<String, String>>()
    private var selectedIndex by mutableIntStateOf(0)
    private val articles = mutableStateListOf<RssArticle>()
    private val favorited = mutableStateSetOf<String>()
    private var loading by mutableStateOf(false)
    private var errorMessage by mutableStateOf<String?>(null)
    private var searchQuery by mutableStateOf("")

    private var articlesFlowJob: Job? = null

    private val editSourceResult = registerForActivityResult(
        StartActivityContract(RssSourceEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.initData(intent) { recomputeTabs() }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.initData(intent) { recomputeTabs() }

        articlesVM.loadResultLiveData.observe(this) { result ->
            if (!articlesVM.isLatestResult(result)) return@observe
            loading = false
            when (result) {
                is RssArticlesLoadResult.Success -> Unit
                is RssArticlesLoadResult.Error -> errorMessage = result.message
            }
        }

        lifecycleScope.launch {
            appDb.rssStarDao.liveAll()
                .catch { AppLog.put("订阅收藏流获取失败", it) }
                .flowOn(IO)
                .collect { stars ->
                    favorited.clear()
                    stars.forEach { favorited.add("${it.origin}|${it.link}") }
                }
        }

        onBackPressedDispatcher.addCallback(this) {
            if (viewModel.searchKey != null) {
                viewModel.searchKey = null
                recomputeTabs()
                return@addCallback
            }
            finish()
        }
    }

    override fun renderCompose() {
        setContent {
            val source = viewModel.rssSource
            val variant = when (viewModel.articleStyle) {
                1 -> io.legado.app.ui.components.list.RssArticleVariant.TOP_IMAGE_COMPACT
                2 -> io.legado.app.ui.components.list.RssArticleVariant.TOP_IMAGE_TALL
                3 -> io.legado.app.ui.components.list.RssArticleVariant.CARD_TOP_IMAGE
                4 -> io.legado.app.ui.components.list.RssArticleVariant.TOP_IMAGE_SHORT
                else -> io.legado.app.ui.components.list.RssArticleVariant.SIDE_IMAGE
            }
            RssSortShell(
                title = viewModel.sourceName ?: getString(R.string.rss),
                tabs = sortList.toList(),
                selectedIndex = selectedIndex,
                onSelectTab = { index ->
                    selectedIndex = index
                    loadSelectedTab()
                },
                articles = articles.toList(),
                favorited = favorited,
                variant = variant,
                loading = loading,
                errorMessage = errorMessage,
                searchVisible = !source?.searchUrl.isNullOrBlank(),
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onSearchSubmit = { submitSearch() },
                actions = buildActions(source),
                onArticleClick = { article -> openArticle(article) },
                onReachBottom = { loadMore() },
                onRefresh = { refreshArticles() },
                onBack = { onBackPressedDispatcher.onBackPressed() },
            )
        }
    }

    private fun buildActions(source: RssSource?): List<RssTopAction> {
        val actions = mutableListOf<RssTopAction>()
        if (!source?.loginUrl.isNullOrBlank()) {
            actions += RssTopAction(label = getString(R.string.login)) { login(source) }
        }
        actions += RssTopAction(label = getString(R.string.refresh_sort)) { refreshSort() }
        actions += RssTopAction(label = getString(R.string.set_source_variable)) { setSourceVariable() }
        actions += RssTopAction(label = getString(R.string.edit_source)) {
            source?.let { editSourceResult.launch { putExtra("sourceUrl", it.sourceUrl) } }
        }
        actions += RssTopAction(label = getString(R.string.switchLayout)) {
            viewModel.switchLayout()
        }
        actions += RssTopAction(label = getString(R.string.read_record)) {
            showDialogFragment(ReadRecordDialog(viewModel.rssSource?.sourceUrl))
        }
        actions += RssTopAction(label = getString(R.string.clear), danger = true) {
            viewModel.clearArticles()
        }
        return actions
    }

    private fun recomputeTabs() {
        lifecycleScope.launch {
            val source = viewModel.rssSource ?: return@launch
            val tabs = when {
                viewModel.searchKey != null -> {
                    val url = source.searchUrl ?: return@launch
                    listOf("搜索" to url)
                }

                !viewModel.sortUrl.isNullOrBlank() -> {
                    val value = viewModel.sortUrl!!
                    runCatching {
                        if (value.isJsonObject()) {
                            GSONStrict.fromJsonObject<Map<String, String>>(value)
                                .getOrThrow()
                                .map { it.key to it.value }
                        } else {
                            listOf("" to value)
                        }
                    }.getOrElse { listOf("" to value) }
                }

                else -> source.sortUrls()
            }
            sortList.clear()
            sortList.addAll(tabs)
            if (selectedIndex >= sortList.size) selectedIndex = 0
            loadSelectedTab()
        }
    }

    private fun loadSelectedTab() {
        val source = viewModel.rssSource ?: return
        if (sortList.isEmpty()) return
        val (sortName, sortUrl) = sortList[selectedIndex]
        articlesVM.init(Bundle().apply {
            putString("sortName", sortName)
            putString("sortUrl", sortUrl)
            putString("searchKey", viewModel.searchKey)
        })
        articlesFlowJob?.cancel()
        articlesFlowJob = lifecycleScope.launch {
            val origin = viewModel.url ?: return@launch
            appDb.rssArticleDao.flowByOriginSort(origin, sortName)
                .catch { AppLog.put("订阅文章流获取失败", it) }
                .flowOn(IO)
                .collect { list ->
                    articles.clear()
                    articles.addAll(list)
                }
        }
        refreshArticles()
    }

    private fun refreshArticles() {
        val source = viewModel.rssSource ?: return
        loading = true
        errorMessage = null
        articlesVM.loadArticles(source)
    }

    private fun loadMore() {
        val source = viewModel.rssSource ?: return
        if (!articlesVM.isLoading) articlesVM.loadMore(source)
    }

    private fun openArticle(article: RssArticle) {
        ReadRss.readRss(this, article, viewModel.rssSource)
    }

    private fun submitSearch() {
        val source = viewModel.rssSource ?: return
        if (searchQuery.isBlank()) return
        start(this, null, source.sourceUrl, searchQuery)
    }

    private fun login(source: RssSource?) {
        startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", source?.sourceUrl)
        }
    }

    private fun refreshSort() {
        viewModel.clearSortCache { recomputeTabs() }
    }

    private fun setSourceVariable() {
        lifecycleScope.launch {
            val source = viewModel.rssSource
            if (source == null) {
                toastOnUi("源不存在")
                return@launch
            }
            val comment = source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = withContext(IO) { source.getVariable() }
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_source_variable),
                    source.getKey(),
                    variable,
                    comment
                )
            )
        }
    }

    override fun setVariable(key: String, variable: String?) {
        viewModel.rssSource?.setVariable(variable)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.initData(intent) { recomputeTabs() }
    }

    override fun onDestroy() {
        super.onDestroy()
        articlesFlowJob?.cancel()
    }

    companion object {
        fun start(context: Context, sortUrl: String?, sourceUrl: String, key: String? = null) {
            context.startActivity<RssSortActivity> {
                putExtra("sortUrl", sortUrl)
                putExtra("sourceUrl", sourceUrl)
                putExtra("key", key)
            }
        }
    }
}
