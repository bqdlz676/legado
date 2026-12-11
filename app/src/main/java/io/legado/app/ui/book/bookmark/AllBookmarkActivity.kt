package io.legado.app.ui.book.bookmark

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateListOf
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
 */
class AllBookmarkActivity : VMBaseActivity<ViewBinding, AllBookmarkViewModel>() {

    override val viewModel by viewModels<AllBookmarkViewModel>()

    override val isComposeContentView = true

    private val bookmarksState = mutableStateListOf<Bookmark>()

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            when (it.requestCode) {
                1 -> viewModel.exportBookmark(uri)
                2 -> viewModel.exportBookmarkMd(uri)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        lifecycleScope.launch {
            appDb.bookmarkDao.flowAll().catch {
                AppLog.put("所有书签界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).collect { list ->
                bookmarksState.clear()
                bookmarksState.addAll(list)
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
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onExport = { exportDir.launch { requestCode = 1 } },
                onExportMd = { exportDir.launch { requestCode = 2 } },
                onItemClick = ::onItemClick,
                onItemLongClick = ::onItemLongClick,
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
}
