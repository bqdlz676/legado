package io.legado.app.core.text.layout.xref

/**
 * 单页字符区间（[charStart] 含、[charEnd] 不含）；页序号即其在章分页表里的下标。
 */
data class PageRange(val charStart: Int, val charEnd: Int)

/** 一章的分页表：按下标取页序；缺失整章表示本章尚未分页。 */
typealias ChapterPages = List<PageRange>

/**
 * 解析后的可跳转目标：章序 + 章内字偏移 + 页序。
 *
 * @property chapterIndex 落章序号；越界钳到首末章。
 * @property charOffset 章内字偏移；超出本章长度钳到章末。
 * @property pageIndex 页序；分页表缺失或本章未分页时为 null。
 * @property clamped 章序/偏移越界被钳制过一次。
 * @property noPaging 分页表缺失，只能给章 + 字偏移，不承诺页序。
 */
data class ResolveResult(
    val chapterIndex: Int,
    val charOffset: Int,
    val pageIndex: Int?,
    val clamped: Boolean,
    val noPaging: Boolean,
)

/**
 * 锚 → 可跳转目标解析。本层不做几何分页，只把坐标钳进合法区间、按上层回灌的分页表
 * 查页；分页表是上层排完后注入的映射，缺失时降级为章 + 字偏移，不臆造页序。
 */
object Resolve {

    /**
     * 解析落点。
     *
     * @param anchor 待解析引文锚。
     * @param chapterLengths 各章字数（下标即章序）；空表视为全书未定长。
     * @param paginatedPages 各章分页表；null 表示分页表整体缺失（[ResolveResult.noPaging]）。
     */
    fun resolve(
        anchor: XrefAnchor,
        chapterLengths: List<Int>,
        paginatedPages: List<ChapterPages>?,
    ): ResolveResult {
        var clamped = false

        val lastChapter = chapterLengths.lastIndex
        var chapter = anchor.chapterIndex
        if (chapter < 0) {
            chapter = 0
            clamped = true
        } else if (lastChapter >= 0 && chapter > lastChapter) {
            chapter = lastChapter
            clamped = true
        }

        val length = chapterLengths.getOrNull(chapter) ?: 0
        var offset = anchor.charOffset
        if (offset < 0) {
            offset = 0
            clamped = true
        } else if (length > 0 && offset > length - 1) {
            offset = length - 1
            clamped = true
        } else if (length == 0) {
            offset = 0
        }

        if (paginatedPages == null) {
            return ResolveResult(chapter, offset, pageIndex = null, clamped, noPaging = true)
        }
        val pages = paginatedPages.getOrNull(chapter)
        if (pages.isNullOrEmpty()) {
            return ResolveResult(chapter, offset, pageIndex = null, clamped, noPaging = true)
        }

        val pageIndex = locatePage(pages, offset)
        return ResolveResult(chapter, offset, pageIndex, clamped, noPaging = false)
    }

    /** 查字偏移落在哪一页；落区间外按边界贴首末页，不返回 null（页表本身非空）。 */
    private fun locatePage(pages: ChapterPages, offset: Int): Int {
        pages.forEachIndexed { index, range ->
            if (offset >= range.charStart && offset < range.charEnd) return index
        }
        return if (offset < pages.first().charStart) 0 else pages.lastIndex
    }
}
