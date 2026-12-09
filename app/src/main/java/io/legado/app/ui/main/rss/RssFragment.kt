package io.legado.app.ui.main.rss

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.base.VMBaseFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.article.RssSortActivity
import io.legado.app.ui.rss.favorites.RssFavoritesActivity
import io.legado.app.ui.rss.read.ReadRssActivity
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.rss.source.manage.RssSourceActivity
import io.legado.app.ui.rss.subscription.RuleSubActivity
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.flowWithLifecycleAndDatabaseChange
import io.legado.app.utils.openUrl
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 订阅界面（落文 Compose 新壳宿主）。
 *
 * 抓取 / 解析 / 入库链路原样保留：订阅源流仍走 [appDb.rssSourceDao]，打开源仍按
 * singleUrl / startHtml 分流到 [ReadRssActivity] 或 [RssSortActivity]；本类只把旧
 * RecyclerView 视图换成 Compose 书卷列表，行动菜单回调仍交 ViewModel。
 *
 * 旧 XML 布局已不 inflate：onCreateView 直接挂 ComposeView，基类构造传 0 占位（对齐 InkShelfFragment 口径）。
 */
class RssFragment() : VMBaseFragment<RssViewModel>(0), MainFragmentInterface {

    constructor(position: Int) : this() {
        val bundle = Bundle()
        bundle.putInt("position", position)
        arguments = bundle
    }

    override val position: Int? get() = arguments?.getInt("position")

    override val viewModel by viewModels<RssViewModel>()

    // Compose 列表状态：宿主收集源流后回填，壳内不复制第二份数据真值。
    private val sourcesState = mutableStateListOf<RssSource>()
    private var errorState by mutableStateOf<String?>(null)
    private var offline by mutableStateOf(false)

    private var groupsFlowJob: Job? = null
    private var rssFlowJob: Job? = null
    private val groups = linkedSetOf<String>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        // 旧 binding 布局不再承载视图；改挂 ComposeView，setContent 进书卷壳。
        val composeView = ComposeView(requireContext())
        composeView.setContent {
            io.legado.app.ui.main.rss.ink.RssSubscriptionShell(
                sources = sourcesState,
                loading = false,
                errorMessage = errorState,
                offline = offline,
                onOpenRuleSub = { startActivity<RuleSubActivity>() },
                onOpen = ::openRss,
                onOverflow = ::showSourceMenu,
                onRetry = { upRssFlowJob() },
                onQueryChange = { upRssFlowJob(it) },
            )
        }
        return composeView
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        initGroupData()
        upRssFlowJob()
    }

    private fun initGroupData() {
        groupsFlowJob?.cancel()
        groupsFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.rssSourceDao.flowEnabledGroups().catch {
                AppLog.put("订阅界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowWithLifecycleAndDatabaseChange(
                viewLifecycleOwner.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.RSS_SOURCE_TABLE_NAME
            ).conflate().collect {
                groups.clear()
                groups.addAll(it)
            }
        }
    }

    private fun upRssFlowJob(searchKey: String? = null) {
        offline = !NetworkUtils.isAvailable()
        rssFlowJob?.cancel()
        rssFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            val flow = when {
                searchKey.isNullOrEmpty() -> appDb.rssSourceDao.flowEnabled()
                searchKey.startsWith("group:") -> {
                    val key = searchKey.substringAfter("group:")
                    appDb.rssSourceDao.flowEnabledByGroup(key)
                }
                else -> appDb.rssSourceDao.flowEnabled(searchKey)
            }
            flow.flowWithLifecycleAndDatabaseChange(
                viewLifecycleOwner.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.RSS_SOURCE_TABLE_NAME
            ).catch {
                errorState = it.localizedMessage
                AppLog.put("订阅界面更新数据出错", it)
            }.flowOn(IO).conflate().collect { list ->
                errorState = null
                sourcesState.clear()
                sourcesState.addAll(list)
            }
        }
    }

    /** 行动菜单：selector 列出 编辑 / 置顶 / 登录 / 停用 / 删除，按序号回调旧 ViewModel 链路。 */
    private fun showSourceMenu(rssSource: RssSource) {
        val labels = listOf("编辑", "置顶", "登录", "停用", "删除")
        requireContext().selector(rssSource.sourceName, labels) { _, index ->
            when (index) {
                0 -> edit(rssSource)
                1 -> toTop(rssSource)
                2 -> login(rssSource)
                3 -> disable(rssSource)
                4 -> del(rssSource)
            }
        }
    }

    private fun openRss(rssSource: RssSource) {
        if (rssSource.singleUrl) {
            viewModel.getSingleUrl(rssSource) { url ->
                if (url.startsWith("http", true)) {
                    ReadRssActivity.start(
                        requireContext(),
                        true,
                        rssSource.sourceUrl,
                        rssSource.sourceName,
                        url
                    )
                } else {
                    context?.openUrl(url)
                }
            }
        } else {
            viewModel.launchRssWithHtml(rssSource, {
                startActivity<RssSortActivity> {
                    putExtra("sourceUrl", rssSource.sourceUrl)
                }
            }) { html ->
                ReadRssActivity.start(
                    requireContext(),
                    true,
                    rssSource.sourceUrl,
                    rssSource.sourceName,
                    startHtml = html
                )
            }
        }
    }

    private fun toTop(rssSource: RssSource) {
        viewModel.topSource(rssSource)
    }

    private fun login(rssSource: RssSource) {
        startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", rssSource.sourceUrl)
        }
    }

    private fun edit(rssSource: RssSource) {
        startActivity<RssSourceEditActivity> {
            putExtra("sourceUrl", rssSource.sourceUrl)
        }
    }

    private fun del(rssSource: RssSource) {
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n" + rssSource.sourceName)
            noButton()
            yesButton {
                viewModel.del(rssSource)
            }
        }
    }

    private fun disable(rssSource: RssSource) {
        viewModel.disable(rssSource)
    }

    // 收藏入口：主壳菜单通道调用，跳转收藏夹页。
    fun openFavorites() {
        startActivity<RssFavoritesActivity>()
    }

    // 阅读记录入口；旧 ReadRecordDialog 逻辑保留。
    fun openReadRecord() {
        showDialogFragment<ReadRecordDialog>()
    }

    // 源管理入口：主壳菜单调用。
    fun openSourceManage() {
        startActivity<RssSourceActivity>()
    }
}
