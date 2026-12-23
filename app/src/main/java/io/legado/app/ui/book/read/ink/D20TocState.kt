package io.legado.app.ui.book.read.ink

/**
 * D20 目录状态（交付 3 接线）。
 *
 * 规格依据：
 *  - 现代文横排列表：章节号 + 章节名 + 页码 + 已读朱砂点；古籍保留竖排列表；
 *  - 横排目录与竖排目录共存，切换方向不丢状态。
 *
 * 边界：本文件只持有目录数据与选择 / 已读标记状态，不碰引擎章节解析；
 * 空目录 / 缺页码 / 越界下标均有明确兜底出口，不抛异常。
 */

/**
 * 目录条目。
 *
 * @property index 章节序号（章节号，从 0 起）。
 * @property title 章节名。
 * @property page 页码；缺页章节记 `-1`，渲染层不显示页码位。
 * @property read 是否已读（已读朱砂点）。
 */
data class TocChapter(
    val index: Int,
    val title: String,
    val page: Int,
    val read: Boolean,
) {
    /** 页码是否有效；`-1` 或缺页视为缺页。 */
    val hasPage: Boolean get() = page >= 0
}

/**
 * 目录状态持有者。
 *
 * 不变式：
 *  - [chapters] 构造期复制入栈，后续外部改原列表不影响本状态；
 *  - [selectedIndex] / [scrollIndex] 在横竖排方向切换时原样保留（切换不丢状态）；
 *  - 空目录下所有选择 / 标记操作均为安全空操作，[selectedIndex] 保持 `null`；
 *  - 越界下标先收敛判定，不落非法下标。
 */
class D20TocState(
    initial: List<TocChapter>,
    /** 当前目录形态方向；与阅读预设方向同源。 */
    var orientation: ReaderScript,
) {
    var chapters: List<TocChapter> = initial.toList()
        private set

    /** 当前选中（待跳转）章节下标；空目录 / 越界为 `null`。 */
    var selectedIndex: Int? = null
        private set

    /** 滚动锚定章节下标；方向切换时保留。 */
    var scrollIndex: Int = 0
        private set

    /** A-8：阅读进度当前章下标（由宿主 `ReadBook.durChapterIndex` 灌入）；越界 / 空目录回落 null。 */
    var currentIndex: Int? = null
        private set

    fun isEmpty(): Boolean = chapters.isEmpty()

    fun chapterAt(index: Int): TocChapter? =
        index.takeIf { it in chapters.indices }?.let { chapters[it] }

    /**
     * 同步目录形态方向（横排 ⇄ 竖排）；只翻转 [orientation]，
     * 选中项与滚动锚定原样保留，实现「切换不丢状态」。
     *
     * @return 同步后的方向。
     */
    fun syncOrientation(script: ReaderScript): ReaderScript {
        orientation = script
        return orientation
    }

    /** 选中章节；越界 / 空目录回落 `null`，不清空既有合法选择以外的状态。 */
    fun select(index: Int?) {
        selectedIndex = index?.takeIf { it in chapters.indices }
    }

    /** A-8：灌入当前阅读章下标；越界收敛，空目录置 null。 */
    fun setCurrentIndex(index: Int?) {
        currentIndex = index?.takeIf { it in chapters.indices }
    }

    /** 滚动锚定到章节；越界收敛到首章（空目录保持 0，不抛异常）。 */
    fun anchorScroll(index: Int) {
        scrollIndex = when {
            chapters.isEmpty() -> 0
            else -> index.coerceIn(chapters.indices)
        }
    }

    /** 标记 / 取消已读；越界下标安全忽略。 */
    fun markRead(index: Int, read: Boolean) {
        val current = chapterAt(index) ?: return
        chapters = chapters.toMutableList().also { list ->
            list[index] = current.copy(read = read)
        }
    }

    /** 长按菜单「标记已读 / 取消已读」翻转；越界安全忽略。 */
    fun toggleRead(index: Int) {
        val current = chapterAt(index) ?: return
        markRead(index, !current.read)
    }

    /** 已读条目数（朱砂点计数，供目录角标 / 统计用）。 */
    val readCount: Int get() = chapters.count { it.read }

    /** 用新章节列表重建目录；保留选中下标在新列表仍合法时，否则清空选择。 */
    fun replaceChapters(next: List<TocChapter>) {
        chapters = next.toList()
        selectedIndex = selectedIndex?.takeIf { it in chapters.indices }
        currentIndex = currentIndex?.takeIf { it in chapters.indices }
        anchorScroll(scrollIndex)
    }
}
