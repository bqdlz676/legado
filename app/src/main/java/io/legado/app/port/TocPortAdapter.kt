package io.legado.app.port

import io.legado.app.core.port.TocHostState
import io.legado.app.core.port.TocPort

/**
 * [TocPort] 的 app 侧桥接实现：把端口目录宿主状态接到既有目录 Fragment / ViewModel。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/book/toc/ChapterListFragment.kt:371-391`
 *   `private fun scrollToChapterIndex(chapterIndex, expandVolume)`；`:393-401`
 *   `scrollToResolvedChapterPosition(chapterIndex)`；`:131` `tvCurrentChapterInfo`
 *   点击回调 `scrollToChapterIndex(durChapterIndex, expandVolume = true)`；
 * - `app/src/main/java/io/legado/app/ui/book/toc/TocListState.kt:39-56`
 *   `setFullChapters(chapters, ..., currentChapterIndex)`；`:88` `showNormal(currentChapterIndex)`；
 * - `app/src/main/java/io/legado/app/ui/book/toc/TocViewModel.kt:86-89`
 *   `fun setTocExpanded(expanded: Boolean)`。
 *
 * 〔接线口径〕本 Adapter 只做端口快照 ↔ 目录入参映射；不在本件内发滚动指令或写偏好库。
 * 绑定点留待调用方改造单按 R3 处理；本件不改既有调用行。
 *
 * 〔未命中显式失败〕切章后「回到当前位置」的滚动收口在 Fragment 私有方法
 * （ChapterListFragment.kt:393-401），端口未暴露滚动位置回写槽；当前章 / 展开态透出留
 * TODO(R3)；不在 Adapter 内自造滚动偏移或持久化展开偏好。
 */
class TocPortAdapter : TocPort {

    private var state: TocHostState = TocHostState(
        chapters = emptyList(),
        current = 0,
        expanded = false,
    )

    override fun snapshot(): TocHostState = state

    override fun selectChapter(index: Int): TocHostState {
        // 映射只留存当前章；滚动定位在上游 Fragment，Adapter 不发滚动指令。
        state = state.copy(current = index)
        return state
    }

    /** 映射到目录高亮章：原样透传当前章序号；越界校验在端口假件 / 上游 Host。 */
    fun mappedCurrent(): Int = state.current

    /** 展开态透出；与当前章位置相互独立，互不并入。 */
    fun mappedExpanded(): Boolean = state.expanded
}
