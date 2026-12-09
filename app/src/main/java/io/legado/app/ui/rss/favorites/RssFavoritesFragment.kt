package io.legado.app.ui.rss.favorites


import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.base.VMBaseFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssStar
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.rss.favorites.ink.RssFavoritesShell
import io.legado.app.ui.rss.read.ReadRss
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 收藏条目列表（落文 Compose 壳宿主）。
 *
 * 收藏流仍走 [appDb.rssStarDao.flowByGroup]，回填 Compose 书卷列表；阅读路由沿用旧
 * [ReadRss] 助手按类型分流，删除收藏的库操作原样保留。
 */
class RssFavoritesFragment() : VMBaseFragment<RssFavoritesViewModel>(R.layout.fragment_rss_articles) {

    constructor(group: String) : this() {
        arguments = Bundle().apply { putString("group", group) }
    }

    override val viewModel by viewModels<RssFavoritesViewModel>()

    private val starsState = mutableStateListOf<RssStar>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val group = arguments?.getString("group") ?: "默认分组"
        val composeView = ComposeView(requireContext())
        composeView.setContent {
            RssFavoritesShell(
                groups = listOf(group),
                currentGroup = group,
                stars = starsState,
                onGroupSelect = {},
                onRead = { star -> readRss(star) },
                onDelete = { star -> delStar(star) },
                onDeleteGroup = {},
                onDeleteAll = {},
            )
        }
        return composeView
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        loadArticles()
    }

    private fun loadArticles() {
        viewLifecycleOwner.lifecycleScope.launch {
            val group = arguments?.getString("group") ?: "默认分组"
            appDb.rssStarDao.flowByGroup(group).catch {
                AppLog.put("收藏文章界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).collect { list ->
                starsState.clear()
                starsState.addAll(list)
            }
        }
    }

    private fun readRss(rssStar: RssStar) {
        ReadRss.readRss(this, rssStar.toRssArticle())
    }

    private fun delStar(rssStar: RssStar) {
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n<" + rssStar.title + ">")
            noButton()
            yesButton {
                appDb.rssStarDao.delete(rssStar.origin, rssStar.link)
            }
        }
    }
}
