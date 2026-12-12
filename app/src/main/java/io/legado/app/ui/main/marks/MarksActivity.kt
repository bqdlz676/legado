package io.legado.app.ui.main.marks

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
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 书摘统一管理页（书签 + 划线）。
 *
 * 〔数据〕书签走 [io.legado.app.data.dao.BookmarkDao.flowAll] 全量流；划线表无全量流，
 * 走 DAO 同步查询 [io.legado.app.data.dao.BookHighlightDao.all] 包一层 flow，删除后手动重查。
 * 两条源均回真实 DAO，不接内存假数据。
 *
 * 〔跳转〕复用既有阅读页口径：[startActivityForBook] 先落 `bookUrl`，再补 `index` / `chapterPos`；
 * 划线额外回传标题长度与锚点原文（与目录页划线点击同一契约 [TocActivityResult]）。
 *
 * 〔边界〕任一 DAO 源抛错抬 [loadFailed]，空态页显失败 + 重试；查不到原书 toast 收口，不崩。
 */
class MarksActivity : VMBaseActivity<ViewBinding, MarksViewModel>() {

    override val viewModel by viewModels<MarksViewModel>()

    override val isComposeContentView = true

    private val bookmarks = mutableStateListOf<Bookmark>()
    private val highlights = mutableStateListOf<BookHighlight>()

    /** DAO 异常呈现闸：任一源查询抛错即抬，交空态页显失败 + 重试，不显假空列表。 */
    private var loadFailed by mutableStateOf(false)

    private val exportDir = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            if (result.requestCode == REQUEST_EXPORT) {
                viewModel.exportMarks(uri, currentEntries())
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        collectBookmarks()
        collectHighlights()
    }

    private fun collectBookmarks() {
        lifecycleScope.launch {
            appDb.bookmarkDao.flowAll()
                .catch {
                    AppLog.put("书摘页读取书签失败\n${it.localizedMessage}", it)
                    loadFailed = true
                }
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    bookmarks.clear()
                    bookmarks.addAll(list)
                }
        }
    }

    private fun collectHighlights() {
        lifecycleScope.launch {
            flow { emit(appDb.bookHighlightDao.all) }
                .catch {
                    AppLog.put("书摘页读取划线失败\n${it.localizedMessage}", it)
                    loadFailed = true
                }
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    highlights.clear()
                    highlights.addAll(list)
                }
        }
    }

    /** 删除后手动重查划线表（无全量流）；书签由 flowAll 自动补发。 */
    private fun refreshHighlights() {
        lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching { appDb.bookHighlightDao.all }
                    .onFailure { AppLog.put("书摘页刷新划线失败\n${it.localizedMessage}", it) }
                    .getOrDefault(emptyList())
            }
            highlights.clear()
            highlights.addAll(list)
        }
    }

    private fun currentEntries(): List<MarkEntry> =
        bookmarks.map { MarkEntry.BookmarkEntry(it) } +
            highlights.map { MarkEntry.HighlightEntry(it) }

    override fun renderCompose() {
        setContent {
            MarksScreen(
                entries = currentEntries(),
                loadFailed = loadFailed,
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onOpen = ::openMark,
                onDelete = ::requestDelete,
                onExport = { exportDir.launch { requestCode = REQUEST_EXPORT } },
                onRetry = {
                    loadFailed = false
                    collectBookmarks()
                    collectHighlights()
                },
            )
        }
    }

    private fun requestDelete(entry: MarkEntry) {
        viewModel.delete(entry, onSuccess = {
            if (entry is MarkEntry.HighlightEntry) refreshHighlights()
        })
    }

    private fun openMark(entry: MarkEntry) {
        lifecycleScope.launch {
            val book = withContext(Dispatchers.IO) {
                when (entry) {
                    is MarkEntry.BookmarkEntry ->
                        appDb.bookDao.getBook(entry.bookName, entry.bookAuthor)
                    is MarkEntry.HighlightEntry ->
                        appDb.bookDao.getBook(entry.highlight.bookUrl)
                            ?: appDb.bookDao.getBook(entry.bookName, entry.bookAuthor)
                }
            }
            if (book == null) {
                toastOnUi("未找到原书，无法跳回")
                return@launch
            }
            startActivityForBook(book) {
                putExtra("index", entry.chapterIndex)
                putExtra("chapterPos", entry.chapterPos)
                if (entry is MarkEntry.HighlightEntry) {
                    val h = entry.highlight
                    putExtra(
                        TocActivityResult.EXTRA_HIGHLIGHT_LAYOUT_TITLE_LENGTH,
                        h.layoutTitleLength,
                    )
                    putExtra(
                        TocActivityResult.EXTRA_HIGHLIGHT_ANCHOR_TEXT,
                        h.bookText.takeIf { h.chapterPosEnd - h.chapterPos == it.length }.orEmpty(),
                    )
                }
            }
        }
    }

    companion object {
        private const val REQUEST_EXPORT = 1
    }
}
