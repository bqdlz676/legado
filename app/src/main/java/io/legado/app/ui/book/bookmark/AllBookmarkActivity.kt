package io.legado.app.ui.book.bookmark

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 所有书签（落文 Compose 壳宿主）。
 *
 * 书签数据流 / 导出契约 / 点击跳转 / 长按详情的库操作原样保留，仍直接走 `bookmarkDao`；
 * 旧 RecyclerView + BookmarkAdapter 由 Compose 书签列表替换。类名与 Manifest 入口不变。
 *
 * 〔状态闸〕首查未回显 LOADING；DAO 抛错抬 [loadFailed] 交空态页显失败 + 重试，不显假空列表；
 * 重试重新订阅全量 Flow，不在宿主内造内存快照。
 */
class AllBookmarkActivity : VMBaseActivity<ViewBinding, AllBookmarkViewModel>() {

    override val viewModel by viewModels<AllBookmarkViewModel>()

    override val isComposeContentView = true

    private val bookmarksState = mutableStateListOf<Bookmark>()

    /** 首查未回显 true；首条流出或异常落档后翻 false。 */
    private var loading by mutableStateOf(true)

    /** DAO 源抛错闸：抬 true 后壳层出失败态 + 重试入口。 */
    private var loadFailed by mutableStateOf(false)

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            when (it.requestCode) {
                1 -> viewModel.exportBookmark(uri)
                2 -> viewModel.exportBookmarkMd(uri)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        collectBookmarks()
    }

    private fun collectBookmarks() {
        loading = true
        loadFailed = false
        lifecycleScope.launch {
            appDb.bookmarkDao.flowAll().catch {
                AppLog.put("所有书签界面获取数据失败\n${it.localizedMessage}", it)
                loadFailed = true
                loading = false
            }.flowOn(IO).collect { list ->
                bookmarksState.clear()
                bookmarksState.addAll(list)
                loading = false
            }
        }
    }

    override fun renderCompose() {
        setContent {
            AllBookmarkScreen(
                title = getString(io.legado.app.R.string.bookmark),
                bookmarks = bookmarksState,
                exportLabel = getString(io.legado.app.R.string.export),
                exportMdLabel = getString(io.legado.app.R.string.export_md),
                loading = loading,
                loadFailed = loadFailed,
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onExport = { exportDir.launch { requestCode = 1 } },
                onExportMd = { exportDir.launch { requestCode = 2 } },
                onRetry = ::collectBookmarks,
                onItemClick = ::onItemClick,
                onItemLongClick = ::onItemLongClick,
                onBatchDelete = ::onBatchDelete,
            )
        }
    }

    private fun onItemClick(bookmark: Bookmark, position: Int) {
        lifecycleScope.launch {
            val book = withContext(IO) {
                appDb.bookDao.getBook(bookmark.bookName, bookmark.bookAuthor)
            }
            if (book == null) {
                showDialogFragment(BookmarkDialog(bookmark, position))
            } else {
                startActivityForBook(book) {
                    putExtra("index", bookmark.chapterIndex)
                    putExtra("chapterPos", bookmark.chapterPos)
                }
            }
        }
    }

    private fun onItemLongClick(bookmark: Bookmark, position: Int) {
        showDialogFragment(BookmarkDialog(bookmark, position))
    }

    /** 批量真删：勾选条目回书签表；列表由全量 Flow 自动补发，不在宿主维护删除快照。 */
    private fun onBatchDelete(bookmarks: List<Bookmark>) {
        viewModel.deleteSelected(bookmarks) { }
    }
}
