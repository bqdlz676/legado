package io.legado.app.ui.rss.favorites

import android.os.Bundle
import androidx.activity.compose.setContent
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
import io.legado.app.data.entities.RssStar
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.rss.read.ReadRss
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 收藏夹（落文 Compose 壳宿主）。
 *
 * 分组流 / 条目流 / 删分组 / 清空收藏的库操作原样保留，仍直接走 `rssStarDao`；
 * 旧 ViewPager + Fragment + TabLayout 容器由 Compose 分组 chips + 条目列表替换。
 * 类名与 Manifest 入口保持不变。
 */
class RssFavoritesActivity : BaseActivity<ViewBinding>() {

    override val isComposeContentView = true

    private val groupList = mutableStateListOf<String>()
    private var currentGroup by mutableStateOf("")
    private val starsState = mutableStateListOf<RssStar>()
    private var starsJob: Job? = null

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            appDb.rssStarDao.flowGroups().catch {
                AppLog.put("订阅分组数据获取失败\n${it.localizedMessage}", it)
            }.distinctUntilChanged().flowOn(IO).collect { groups ->
                groupList.clear()
                groupList.addAll(groups)
                if (currentGroup.isBlank() && groups.isNotEmpty()) {
                    currentGroup = groups.first()
                }
                upStars()
            }
        }
    }

    override fun renderCompose() {
        setContent {
            RssFavoritesScreen(
                title = getString(R.string.favorite),
                groups = groupList,
                currentGroup = currentGroup,
                stars = starsState,
                deleteGroupLabel = getString(R.string.delete_select_group),
                deleteAllLabel = getString(R.string.delete_all),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onGroupSelect = { group ->
                    currentGroup = group
                    upStars()
                },
                onRead = ::readRss,
                onDelete = ::delStar,
                onDeleteGroup = ::deleteGroup,
                onDeleteAll = ::deleteAll,
            )
        }
    }

    private fun upStars() {
        starsJob?.cancel()
        val group = currentGroup.takeIf { it.isNotBlank() } ?: return
        starsJob = lifecycleScope.launch {
            appDb.rssStarDao.flowByGroup(group).catch {
                AppLog.put("订阅文章界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).collect { list ->
                starsState.clear()
                starsState.addAll(list)
            }
        }
    }

    private fun readRss(star: RssStar) {
        ReadRss.readRss(this, star.toRecord())
    }

    private fun delStar(star: RssStar) {
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n<" + star.title + ">")
            noButton()
            yesButton {
                appDb.rssStarDao.delete(star.origin, star.link)
            }
        }
    }

    private fun deleteGroup() {
        if (groupList.isEmpty()) return
        val group = currentGroup.ifBlank { groupList.first() }
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n<" + group + ">" + getString(R.string.group))
            noButton()
            yesButton {
                appDb.rssStarDao.deleteByGroup(group)
            }
        }
    }

    private fun deleteAll() {
        alert(R.string.draw) {
            setMessage(
                getString(R.string.sure_del) + "\n<" + getString(R.string.all) + ">"
                    + getString(R.string.favorite)
            )
            noButton()
            yesButton {
                appDb.rssStarDao.deleteAll()
            }
        }
    }
}
