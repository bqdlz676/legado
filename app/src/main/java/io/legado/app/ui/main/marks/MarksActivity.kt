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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 书摘统一管理页（书签 + 划线）。
 *
 * 〔数据〕书签、划线两表均走 DAO 全量 Flow 真订阅（书签 `bookmarkDao.flowAll`、
 * 划线 `bookHighlightDao.flowAll`）；表内新增 / 删除由 Room 自动补发，页内不做手动重查。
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

    /** 双源首查未回显 true；两条书签 / 划线源都首条流出或异常落档后翻 false。 */
    private var loading by mutableStateOf(true)

    /** 待收尾的数据源计数：书签 + 划线各一；首条流出或异常各收一档。 */
    private var pendingSources = 2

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
                    markSourceDone()
                }
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    bookmarks.clear()
                    bookmarks.addAll(list)
                    markSourceDone()
                }
        }
    }

    private fun collectHighlights() {
        lifecycleScope.launch {
            appDb.bookHighlightDao.flowAll()
                .catch {
                    AppLog.put("书摘页读取划线失败\n${it.localizedMessage}", it)
                    loadFailed = true
                    markSourceDone()
                }
                .flowOn(Dispatchers.IO)
                .collect { list ->
                    highlights.clear()
                    highlights.addAll(list)
                    markSourceDone()
                }
        }
    }

    /** 单源首档收尾：两源都落档后才摘掉加载闸；重复补发不重复计数。 */
    private fun markSourceDone() {
        if (pendingSources > 0) pendingSources -= 1
        if (pendingSources == 0) loading = false
    }

    private fun currentEntries(): List<MarkEntry> =
        bookmarks.map { MarkEntry.BookmarkEntry(it) } +
            highlights.map { MarkEntry.HighlightEntry(it) }

    override fun renderCompose() {
        setContent {
            MarksScreen(
                entries = currentEntries(),
                loading = loading,
                loadFailed = loadFailed,
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onOpen = ::openMark,
                onDelete = ::requestDelete,
                onBatchDelete = ::requestBatchDelete,
                onExport = { exportDir.launch { requestCode = REQUEST_EXPORT } },
                onRetry = {
                    loadFailed = false
                    loading = true
                    pendingSources = 2
                    collectBookmarks()
                    collectHighlights()
                },
            )
        }
    }

    private fun requestDelete(entry: MarkEntry) {
        viewModel.delete(entry, onSuccess = { })
    }

    /** 批量真删：删勾选条目，成功回显删除条数；列表由全量 Flow 自动补发。 */
    private fun requestBatchDelete(entries: List<MarkEntry>) {
        viewModel.deleteSelected(entries) { count ->
            toastOnUi("已删除 $count 条书摘")
        }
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
