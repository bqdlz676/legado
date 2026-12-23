package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ink.BookSearchHit
import io.legado.app.ui.book.read.ink.BookSearchState
import io.legado.app.ui.book.read.ink.InkBookSearchCore
import io.legado.app.ui.book.read.ink.InkBookSearchPanel
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.searchContent.SearchResult
import io.legado.app.utils.activity
import io.legado.app.utils.invisible
import io.legado.app.utils.visible

/**
 * 书内搜索界面菜单（旧 View 壳保留，内部承载切到 ink Compose 承接件）。
 *
 * 对外口径逐字冻结：构造 [SearchMenu] (context, attrs)、[selectedSearchResult]、
 * [previousSearchResult]、[bottomMenuVisible]、[upSearchResultList]、[runMenuIn] /
 * [runMenuOut]、[updateSearchInfo]、[updateSearchResultIndex] 与 [CallBack] 签名不变。
 *
 * 承接落点：命中清单 / 选中下标 / 段内高亮区间 → [InkBookSearchCore] 纯逻辑；命中分组
 * 面板 → [InkBookSearchPanel]。旧壳的上一条 / 下一条 / 回主菜单 / 退出 / 结果计数回显
 * 条目全量保留，回调仍走既有 [CallBack]。
 */
class SearchMenu @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val callBack: CallBack get() = activity as CallBack

    private val searchResultList: MutableList<SearchResult> = mutableListOf()
    private var currentSearchResultIndex: Int = -1
    private var lastSearchResultIndex: Int = -1

    private val hasSearchResult: Boolean
        get() = searchResultList.isNotEmpty()

    /** 旧壳同名公开位：当前选中命中（宿主按下标读取）。 */
    val selectedSearchResult: SearchResult?
        get() = searchResultList.getOrNull(currentSearchResultIndex)

    /** 旧壳同名公开位：上一条选中命中。 */
    val previousSearchResult: SearchResult?
        get() = searchResultList.getOrNull(lastSearchResultIndex)

    /** 旧壳同名公开位：底栏是否在场（宿主导航栏配色判定读取）。 */
    val bottomMenuVisible get() = menuVisible

    private var menuVisible by mutableStateOf(false)
    private var searchState by mutableStateOf(BookSearchState())
    private var searchInfo by mutableStateOf("")
    private var onMenuOutEnd: (() -> Unit)? = null
    private var isMenuOutAnimating = false

    init {
        attachCompose()
        updateSearchInfo()
    }

    private fun attachCompose() {
        val composeView = ComposeView(context).apply {
            setContent { MenuContent() }
        }
        addView(
            composeView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    fun upSearchResultList(resultList: List<SearchResult>) {
        searchResultList.clear()
        searchResultList.addAll(resultList)
        currentSearchResultIndex = -1
        lastSearchResultIndex = -1
        val hits = resultList.map { it.toHit() }
        searchState = InkBookSearchCore.applyHits(resultList.firstOrNull()?.query.orEmpty(), hits)
        updateSearchInfo()
    }

    fun runMenuIn() {
        menuVisible = true
        visible(true)
        callBack.upSystemUiVisibility()
    }

    fun runMenuOut(onMenuOutEnd: (() -> Unit)? = null) {
        if (isMenuOutAnimating) {
            return
        }
        this.onMenuOutEnd = onMenuOutEnd
        if (menuVisible) {
            isMenuOutAnimating = true
            menuVisible = false
            isMenuOutAnimating = false
            onMenuOutEnd?.invoke()
            callBack.upSystemUiVisibility()
        }
    }

    @SuppressLint("SetTextI18n")
    fun updateSearchInfo() {
        ReadBook.curTextChapter?.let {
            searchInfo = "${context.getString(R.string.search_content_size)}: ${searchResultList.size} / 当前章节: ${it.title}"
        }
    }

    fun updateSearchResultIndex(updateIndex: Int) {
        if (!hasSearchResult) {
            lastSearchResultIndex = -1
            currentSearchResultIndex = -1
            searchState = searchState.copy(selected = -1)
            return
        }
        lastSearchResultIndex = currentSearchResultIndex
        currentSearchResultIndex = when {
            updateIndex < 0 -> 0
            updateIndex >= searchResultList.size -> searchResultList.size - 1
            else -> updateIndex
        }
        searchState = InkBookSearchCore.select(searchState, currentSearchResultIndex)
    }

    private fun navigateSearchResult(delta: Int) {
        if (!hasSearchResult) return
        updateSearchResultIndex(currentSearchResultIndex + delta)
        searchResultList.getOrNull(currentSearchResultIndex)?.let {
            callBack.navigateToSearch(it, currentSearchResultIndex)
        }
    }

    private fun SearchResult.toHit(): BookSearchHit = BookSearchHit(
        chapterIndex = chapterIndex,
        chapterTitle = chapterTitle,
        pageIndex = pageIndex,
        snippet = resultText,
        query = query,
    )

    // ── Compose 组合 ──

    @Composable
    private fun MenuContent() {
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth()) {
                BasicText(
                    text = searchInfo,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = InkTokens.textSecondary,
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
                InkBookSearchPanel(
                    state = searchState,
                    onLaunch = { query -> callBack.openSearchActivity(query) },
                    onJump = { hit -> jumpToHit(hit) },
                )
            }

            Row(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkIconButton(onClick = { navigateSearchResult(-1) }, enabled = hasSearchResult) {
                    ActionLabel(context.getString(R.string.skip_previous))
                }
                InkIconButton(onClick = { navigateSearchResult(1) }, enabled = hasSearchResult) {
                    ActionLabel(context.getString(R.string.skip_next))
                }
                InkIconButton(onClick = {
                    runMenuOut { callBack.openSearchActivity(selectedSearchResult?.query) }
                }) {
                    ActionLabel(context.getString(R.string.search_result))
                }
                InkIconButton(onClick = {
                    runMenuOut {
                        callBack.cancelSelect()
                        callBack.showMenuBar()
                        this@SearchMenu.invisible()
                    }
                }) {
                    ActionLabel(context.getString(R.string.main_menu))
                }
                InkIconButton(onClick = { runMenuOut { callBack.exitSearchMenu() } }) {
                    ActionLabel(context.getString(R.string.exit))
                }
            }
        }
    }

    private fun jumpToHit(hit: BookSearchHit) {
        val index = searchResultList.indexOfFirst {
            it.chapterIndex == hit.chapterIndex &&
                    it.pageIndex == hit.pageIndex &&
                    it.resultText == hit.snippet &&
                    it.query == hit.query
        }
        if (index >= 0) {
            updateSearchResultIndex(index)
            callBack.navigateToSearch(searchResultList[index], index)
        }
    }

    @Composable
    private fun ActionLabel(text: String) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
                color = InkTokens.textSecondary,
            ),
        )
    }

    interface CallBack {
        var isShowingSearchResult: Boolean
        fun openSearchActivity(searchWord: String?)
        fun showSearchSetting()
        fun upSystemUiVisibility()
        fun exitSearchMenu()
        fun showMenuBar()
        fun navigateToSearch(searchResult: SearchResult, index: Int)
        fun onMenuShow()
        fun onMenuHide()
        fun cancelSelect()
    }
}
