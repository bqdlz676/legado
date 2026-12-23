package io.legado.app.core.paginate.flow

import io.legado.app.core.paginate.pager.PageSlice
import io.legado.app.core.paginate.pager.Paginator

/**
 * 多章行流装配器：把各章行列表拼接成一条全局行流，再交分页器出全局页表，并记录每页
 * 归属哪一章。
 *
 * 〔章界口径〕章与章之间不强制另起页——上一章余行可与下一章首行同页接排，阅读流不被
 * 章界打断；但每一页归属的章序号单独留存（[chapterOfPage]），供目录跳转、章首定位、
 * 锚点回查使用。章内空行也算行，保持行号与原文行序一一对应。
 *
 * 〔纯度〕纯装配：不读 IO / 时钟 / 随机；入参列表不被改动，分页结果确定性可复现。
 */
class ChapterFlow(private val paginator: Paginator) {

    /** 每页归属章序号（0 起始），与最近一次 [load] 出的页表同长；未加载为空表。 */
    private var pageChapter: List<Int> = emptyList()

    /**
     * 装载章节行流并出全局页表。
     *
     * @param chapters 各章行列表；空表 / 全空章返回空页表
     * @return 全局页表（[PageSlice.startLine] 为跨章全局行号）
     */
    fun load(chapters: List<List<String>>): List<PageSlice> {
        val totalLines = chapters.sumOf { it.size }
        val slices = paginator.paginate(totalLines)

        val chapterStarts = ArrayList<Int>(chapters.size)
        var acc = 0
        for (chapter in chapters) {
            chapterStarts += acc
            acc += chapter.size
        }

        pageChapter = slices.map { slice ->
            chapterOfGlobalLine(slice.startLine, chapterStarts, chapters.size)
        }
        return slices
    }

    /**
     * 查某页归属的章序号。
     *
     * @param page 页序号（0 起始）
     * @return 章序号；页号越界或未加载返回 -1（哨兵，不抛异常）
     */
    fun chapterOfPage(page: Int): Int {
        if (page < 0 || page >= pageChapter.size) return -1
        return pageChapter[page]
    }

    /** 全局行号 → 章序号：从末章向前找首个起点不大于该行号的章；空流归 0。 */
    private fun chapterOfGlobalLine(
        line: Int,
        starts: List<Int>,
        chapterCount: Int,
    ): Int {
        for (i in chapterCount - 1 downTo 0) {
            if (line >= starts[i]) return i
        }
        return 0
    }
}
