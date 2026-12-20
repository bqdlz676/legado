package io.legado.app.ui.book.read

import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.help.IntentData
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.searchContent.ContentSearchAnchor
import io.legado.app.ui.book.searchContent.ContentSearchAnchorException
import io.legado.app.ui.book.searchContent.SearchResult
import io.legado.app.utils.invisible
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 全文搜索子系统控制器：搜索界面启动、结果跳转代际与定位高亮收口在此。
 * 纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；宿主视图、状态与 VM 经
 * [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class SearchController(private val activity: ReadBookActivity) {

    private var openSearchJob: Job? = null
    private var searchJumpJob: Job? = null
    private var searchJumpGeneration = 0L

    /**
     * 打开搜索界面
     */
    fun openSearchActivity(searchWord: String?) {
        val book = ReadBook.book ?: return
        activity.readView.updateScrollReadPosition()
        val chapterIndex = ReadBook.durChapterIndex
        val chapterPosition = ReadBook.durChapterPos
        val chapter = ReadBook.curTextChapter?.takeIf {
            it.isCompleted && it.chapter.bookUrl == book.bookUrl && it.chapter.index == chapterIndex
        }
        val query = searchWord ?: activity.readViewModel.searchContentQuery
        val results = activity.readViewModel.searchResultList?.takeIf { it.firstOrNull()?.query == query }
        val resultIndex = activity.readViewModel.searchResultIndex
        openSearchJob?.cancel()
        openSearchJob = activity.lifecycleScope.launch {
            val anchor = withContext(Default) {
                chapter?.let {
                    ContentSearchAnchor.capture(
                        chapterIndex, it.getContent(), it.layoutTitleLength, chapterPosition,
                    )
                }
            }
            activity.launchSearchContent {
                putExtra("bookUrl", book.bookUrl)
                putExtra("searchChapterIndex", chapterIndex)
                putExtra("searchAnchorKey", IntentData.put(anchor))
                putExtra("searchWord", query)
                putExtra("searchResultIndex", resultIndex)
                results?.let {
                    IntentData.put("searchResultList", it)
                }
            }
        }
    }

    // 退出全文搜索
    fun exitSearchMenu() {
        searchJumpGeneration++
        searchJumpJob?.cancel()
        if (activity.isShowingSearchResult) {
            activity.isShowingSearchResult = false
            activity.exposedSearchMenu.invalidate()
            activity.exposedSearchMenu.invisible()
            ReadBook.clearSearchResult()
            activity.readView.cancelSelect(true)
        }
    }

    /* 全文搜索跳转 */
    fun navigateToSearch(searchResult: SearchResult, index: Int) {
        activity.readViewModel.searchResultIndex = index
        skipToSearch(searchResult)
    }

    /* 全文搜索跳转 */
    internal fun skipToSearch(searchResult: SearchResult) {
        val generation = ++searchJumpGeneration
        searchJumpJob?.cancel()
        if (searchResult.chapterIndex != ReadBook.durChapterIndex) {
            activity.readViewModel.openChapter(searchResult.chapterIndex) {
                if (generation == searchJumpGeneration) jumpToPosition(searchResult, generation)
            }
        } else {
            jumpToPosition(searchResult, generation)
        }
    }

    private fun jumpToPosition(searchResult: SearchResult, generation: Long) {
        val curTextChapter = ReadBook.curTextChapter ?: return
        searchJumpJob?.cancel()
        searchJumpJob = activity.lifecycleScope.launch {
            activity.exposedSearchMenu.updateSearchInfo()
            val searchResultPositions = try {
                withContext(Default) {
                    activity.readViewModel.searchResultPositions(curTextChapter, searchResult)
                }
            } catch (_: ContentSearchAnchorException) {
                activity.toastOnUi(R.string.content_search_result_unavailable)
                return@launch
            }
            if (generation != searchJumpGeneration || ReadBook.curTextChapter !== curTextChapter) return@launch
            val (pageIndex, lineIndex, charIndex, addLine, charIndex2) = searchResultPositions
            ReadBook.skipToPage(pageIndex) {
                if (generation != searchJumpGeneration || ReadBook.curTextChapter !== curTextChapter) return@skipToPage
                if (searchResultPositions[5] <= 0) {
                    activity.readView.cancelSelect(true)
                    return@skipToPage
                }
                activity.isSelectingSearchResult = true
                activity.readView.curPage.selectStartMoveIndex(0, lineIndex, charIndex)
                when (addLine) {
                    0 -> activity.readView.curPage.selectEndMoveIndex(
                        0,
                        lineIndex,
                        charIndex + searchResultPositions[5] - 1
                    )

                    1 -> activity.readView.curPage.selectEndMoveIndex(
                        0, lineIndex + 1, charIndex2
                    )
                    //consider change page, jump to scroll position
                    -1 -> activity.readView.curPage.selectEndMoveIndex(1, 0, charIndex2)
                }
                activity.readView.isTextSelected = true
                activity.isSelectingSearchResult = false
            }
        }
    }
}
