package io.legado.app.ui.book.bookmark

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.startActivityForBook
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · 全部书签宿主（Compose 自绘壳）。
 *
 * 类名与 Manifest 入口不变；列表编排归 [AllBookmarkScreen]，导出落库归 [AllBookmarkViewModel]。
 * 旧 XML 布局 / ViewBinding / [BookmarkAdapter] / [BookmarkDecoration] 全部拆除。
 */
class AllBookmarkActivity : FragmentActivity() {

    private val viewModel by viewModels<AllBookmarkViewModel>()

    private val exportDir = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        when (result.requestCode) {
            1 -> viewModel.exportBookmark(uri)
            2 -> viewModel.exportBookmarkMd(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val bookmarks by produceState<List<Bookmark>>(emptyList()) {
                appDb.bookmarkDao.flowAll()
                    .catch { AppLog.put("所有书签界面获取数据失败\n${it.localizedMessage}", it) }
                    .flowOn(IO)
                    .collect { value = it }
            }
            AllBookmarkScreen(
                bookmarks = bookmarks,
                onBack = ::finish,
                onExportJson = { exportDir.launch { requestCode = 1 } },
                onExportMd = { exportDir.launch { requestCode = 2 } },
                onOpen = ::openBookmark,
                onEdit = { bookmark, position ->
                    BookmarkDialog(bookmark, position).show(supportFragmentManager, "bookmarkEdit")
                },
            )
        }
    }

    private fun openBookmark(bookmark: Bookmark, position: Int) {
        lifecycleScope.launch {
            val book = withContext(IO) {
                appDb.bookDao.getBook(bookmark.bookName, bookmark.bookAuthor)
            }
            if (book == null) {
                BookmarkDialog(bookmark, position).show(supportFragmentManager, "bookmarkEdit")
            } else {
                startActivityForBook(book) {
                    putExtra("index", bookmark.chapterIndex)
                    putExtra("chapterPos", bookmark.chapterPos)
                }
            }
        }
    }
}
