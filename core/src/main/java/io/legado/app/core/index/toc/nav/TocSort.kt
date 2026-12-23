package io.legado.app.core.index.toc.nav

/**
 * 目录三档稳定排序纯规则内核：按章序 / 字数 / 更新时间。
 *
 * 为什么归 core/index：排序键与稳定序裁决是给定扁平条目表后的纯规则，可在纯 JVM 下单测；
 * 本件不读时钟 / 网络、不就地改动入参列表，不引用平台包与视觉层包。排序后的面板渲染归接线层。
 *
 * 〔口径冻结〕
 * - 三档键：[TocSortKey.ChapterNo] 章序升序为天然顺序；[TocSortKey.CharCount] 字数；
 *   [TocSortKey.UpdateTime] 更新时间戳。
 * - 稳定排序：同键值保持原表相对次序；兜底tie-break 恒为章序升序，与主档方向无关，避免同值
 *   条目哈希序漂移。
 * - 升 / 降向由 [descending] 控制；空表原样返回空表，不抛异常。
 */
object TocSort {

    /** 排序键三档；封闭枚举，未知档不出现。 */
    enum class TocSortKey {
        ChapterNo,
        CharCount,
        UpdateTime,
    }

    /**
     * 排序门面：选主档比较器 → 按方向翻转主档 → 章序升序兜底 → 稳定排序。
     * 本函数纯：同输入两次调用结果逐章序一致。
     */
    fun sort(
        items: List<TocCursor.NavChapter>,
        key: TocSortKey,
        descending: Boolean = false,
    ): List<TocCursor.NavChapter> {
        if (items.size <= 1) return items.toList()

        val primary: Comparator<TocCursor.NavChapter> = when (key) {
            TocSortKey.ChapterNo -> compareBy { it.chapterNo }
            TocSortKey.CharCount -> compareBy { it.charCount }
            TocSortKey.UpdateTime -> compareBy { it.updatedAt }
        }
        val directed = if (descending) primary.reversed() else primary
        val full = directed.then(compareBy<TocCursor.NavChapter> { it.chapterNo })
        return items.sortedWith(full)
    }
}
