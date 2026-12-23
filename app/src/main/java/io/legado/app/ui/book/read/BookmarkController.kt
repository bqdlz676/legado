package io.legado.app.ui.book.read

import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.bookmark.BookmarkDialog
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 书签子系统控制器：当前页书签的新增 / 切换 / 删除、数据库观察流与页码指示器收口在此。
 * 纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；宿主视图与段落模式态经
 * [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class BookmarkController(private val activity: ReadBookActivity) {

    private var bookmarkJob: Job? = null
    private val bookmarkToggleMutex = Mutex()
    private var bookmarkTogglePending = false
    private var bookmarkBookKey: Pair<String, String>? = null
    private var bookmarks: List<Bookmark> = emptyList()

    fun addBookmark() {
        val book = ReadBook.book
        val page = ReadBook.curTextChapter?.getPage(ReadBook.durPageIndex)
        if (book != null && page != null) {
            val bookmark = book.createBookMark().apply {
                chapterIndex = ReadBook.durChapterIndex
                chapterPos = ReadBook.durChapterPos
                chapterName = page.title
                bookText = page.text.trim()
            }
            activity.showDialogFragment(BookmarkDialog(bookmark))
        }
    }

    fun toggleBookmark() {
        if (bookmarkTogglePending) return
        val book = ReadBook.book ?: return
        if (activity.paragraphModeActive) activity.paragraphReadView.reportTopItem()
        val page = if (activity.paragraphModeActive) {
            ReadBook.curTextChapter?.getPageByReadPos(ReadBook.durChapterPos) ?: return
        } else activity.readView.curPage.textPage
        if (page.lines.isEmpty()) {
            activity.toastOnUi(R.string.create_bookmark_error)
            return
        }
        val pageStart = page.chapterPosition
        val pageEnd = pageStart + page.charSize
        bookmarkTogglePending = true
        activity.lifecycleScope.launch {
            var awaitingConfirmation = false
            try {
                val confirmDelete = bookmarkToggleMutex.withLock {
                    val pageBookmarks = withContext(IO) {
                        appDb.bookmarkDao.getByBook(book.name, book.author).filter {
                            it.chapterIndex == page.chapterIndex && it.chapterPos in pageStart..<pageEnd
                        }
                    }
                    when {
                        pageBookmarks.size > 1 -> pageBookmarks
                        pageBookmarks.isNotEmpty() -> {
                            deleteBookmarks(pageBookmarks)
                            null
                        }

                        else -> {
                            val bookmark = book.createBookMark().apply {
                                chapterIndex = page.chapterIndex
                                chapterPos = pageStart
                                chapterName = page.title
                                bookText = page.text.trim()
                            }
                            withContext(IO) {
                                appDb.bookmarkDao.insert(bookmark)
                            }
                            activity.toastOnUi(R.string.bookmark_added)
                            null
                        }
                    }
                }
                confirmDelete?.let { pageBookmarks ->
                    var deleteConfirmed = false
                    activity.alert(titleResource = R.string.bookmark) {
                        setMessage(activity.getString(R.string.delete_page_bookmarks, pageBookmarks.size))
                        okButton {
                            deleteConfirmed = true
                            activity.lifecycleScope.launch {
                                try {
                                    bookmarkToggleMutex.withLock {
                                        deleteBookmarks(pageBookmarks)
                                    }
                                } finally {
                                    bookmarkTogglePending = false
                                }
                            }
                        }
                        noButton()
                        onDismiss {
                            if (!deleteConfirmed) {
                                bookmarkTogglePending = false
                            }
                        }
                    }
                    awaitingConfirmation = true
                }
            } finally {
                if (!awaitingConfirmation) {
                    bookmarkTogglePending = false
                }
            }
        }
    }

    private suspend fun deleteBookmarks(pageBookmarks: List<Bookmark>) {
        withContext(IO) {
            appDb.bookmarkDao.delete(*pageBookmarks.toTypedArray())
        }
        activity.toastOnUi(R.string.bookmark_removed)
    }

    fun observeBookmarks() {
        val book = ReadBook.book ?: return
        val bookKey = book.name to book.author
        if (bookmarkBookKey == bookKey) return
        bookmarkJob?.cancel()
        bookmarkBookKey = bookKey
        bookmarks = emptyList()
        bookmarkJob = activity.lifecycleScope.launch {
            appDb.bookmarkDao.flowByBook(book.name, book.author).collect {
                bookmarks = it
                upBookmarkIndicator()
            }
        }
    }

    fun resetBookmarkObserver() {
        bookmarkJob?.cancel()
        bookmarkJob = null
        bookmarkBookKey = null
        bookmarks = emptyList()
        activity.readView.curPage.showBookmarkIndicator(false)
    }

    fun upBookmarkIndicator() {
        val pageView = activity.readView.curPage
        val textPage = pageView.textPage
        val hasBookmark = textPage.lines.isNotEmpty() && bookmarks.any {
            it.chapterIndex == textPage.chapterIndex && textPage.containPos(it.chapterPos)
        }
        val showIndicator = AppConfig.pullToToggleBookmark &&
                !activity.readView.isScroll && hasBookmark
        pageView.showBookmarkIndicator(showIndicator)
    }
}
