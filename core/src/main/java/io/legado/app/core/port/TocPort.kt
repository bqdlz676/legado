package io.legado.app.core.port

/**
 * 目录端口（FU-217，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕目录的「章集 / 当前章 / 展开态」宿主状态若直绑既有目录件
 * （`app/src/main/java/io/legado/app/ui/book/toc/ChapterListFragment.kt:371-391`
 * `scrollToChapterIndex(...)`、`:393-401` `scrollToResolvedChapterPosition(...)`），
 * 功能编排无法在纯 JVM 单测里断言「切章后目录回到当前位置、不停在首章」。本端口只出
 * [TocHostState] 快照；生产实现桥既有目录 Fragment / ViewModel，测试落内存假件。
 *
 * 〔职责边界〕
 * - 本件：章集 + 当前章 + 展开态快照；不做滚动定位、不持久化展开偏好。
 * - Host：选中章后回写当前章；目录视图必须把位置收回到当前章，禁止停在首章。
 * - 视觉侧：按快照画高亮与展开；不自行改写 current。
 *
 * 〔对照组·查重留痕〕同域既有件：`core/text/layout/toc/TocEntry.kt`（目录条目布局模型，
 * 非宿主态）、`core/index/TocPositionTracker.kt`（位置漂移追踪，非章集快照）、
 * `app/ui/book/toc/TocListState.kt:39-56` `setFullChapters(...)`（列表装配，非端口）；
 * 全仓无既有 `*TocPort` / `*ChapterPort`，故本件不挂 2 后缀
 * （R5：同域已有端口才并挂 2 后缀作对照组）。
 *
 * 〔纯度口径〕零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import；快照不可变，
 * 越界入参拒收并留痕，不抛异常穿透、不返回 `null` 快照。
 */
interface TocPort {

    /** 当前目录宿主状态快照；不可变，视觉侧只读它画。 */
    fun snapshot(): TocHostState

    /**
     * 选中指定章，返回更新后的目录宿主状态。
     *
     * @param index 章序号（与 [TocChapter.index] 对齐）；越界拒收，当前章不变。
     */
    fun selectChapter(index: Int): TocHostState
}

/** 目录章条目（纯数据；不携平台列表句柄）。 */
data class TocChapter(
    val index: Int,
    val title: String,
)

/**
 * 目录宿主状态快照（纯数据）。
 *
 * @param chapters 章集；整体替换，不就地改字段。
 * @param current 当前章序号；选中后必须回写到被选章，不得回落首章。
 * @param expanded 卷册是否展开；与当前章位置相互独立。
 */
data class TocHostState(
    val chapters: List<TocChapter>,
    val current: Int,
    val expanded: Boolean,
)

/**
 * 内存假件：状态可脚本切换，选中记录按发生序留痕；供纯 JVM 单测注入，不是生产实现。
 *
 * @param initial 初始目录宿主状态。
 */
class FakeTocPort(initial: TocHostState) : TocPort {

    private var state: TocHostState = initial
    private val selections: MutableList<Int> = mutableListOf()

    override fun snapshot(): TocHostState = state

    override fun selectChapter(index: Int): TocHostState {
        // 越界属坏入参：以 -1 占位留痕，当前章与章集都不动。
        if (index < 0 || index >= state.chapters.size) {
            selections += -1
            return state
        }
        selections += index
        state = state.copy(current = index)
        return state
    }

    /** 已登记选中记录（发生序，只读副本）；越界项记 -1。 */
    fun recordedSelections(): List<Int> = selections.toList()

    /** 脚本切换展开态；整体替换快照字段。 */
    fun toggleExpanded(): TocHostState {
        state = state.copy(expanded = !state.expanded)
        return state
    }
}
