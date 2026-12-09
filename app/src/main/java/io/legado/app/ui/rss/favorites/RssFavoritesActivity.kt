@file:Suppress("DEPRECATION")

package io.legado.app.ui.rss.favorites

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssStar
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.rss.favorites.ink.RssFavoritesShell
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 收藏夹（落文 Compose 壳宿主）。
 *
 * 分组流 / 收藏条目流 / 删除分组 / 清空收藏的库操作原样保留，仍直接走 `rssStarDao`；本类只把
 * 旧 ViewPager + TabLayout 容器换成 Compose 壳（分组 chips + 书卷条目 + 离线 / 失败兜底）。
 */
class RssFavoritesActivity : AppCompatActivity() {

    private val groupList = mutableStateListOf<String>()
    private var currentGroup by mutableStateOf("")
    private val starsState = mutableStateListOf<RssStar>()
    private var offline by mutableStateOf(false)
    private var errorState by mutableStateOf<String?>(null)

    private var starsJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 离线判断接既有 NetworkUtils：断网时不发网络请求，收藏条目仍由 DAO 流回填，壳层以顶部离线轻提示呈现。
        offline = !NetworkUtils.isAvailable()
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
        setContent {
            RssFavoritesShell(
                groups = groupList,
                currentGroup = currentGroup,
                stars = starsState,
                offline = offline,
                errorMessage = errorState,
                onGroupSelect = { group ->
                    currentGroup = group
                    upStars()
                },
                onRead = { star -> readRss(star) },
                onDelete = { star -> delStar(star) },
                onDeleteGroup = ::deleteGroup,
                onDeleteAll = ::deleteAll,
                onRetry = {
                    offline = !NetworkUtils.isAvailable()
                    upStars()
                },
            )
        }
    }

    private fun upStars() {
        starsJob?.cancel()
        val group = currentGroup.takeIf { it.isNotBlank() } ?: return
        starsJob = lifecycleScope.launch {
            appDb.rssStarDao.flowByGroup(group).catch {
                errorState = it.localizedMessage
                AppLog.put("收藏文章界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).collect { list ->
                errorState = null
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
