package io.legado.app.ui.book.read

import io.legado.app.data.entities.BookChapter
import io.legado.app.help.config.ReaderInfoPart
import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues
import io.legado.app.ui.book.read.ink.InkPageProgressCore
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.page.provider.ChapterTitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读页空页兜底 / 字段缺失兜底的可执行证据（纯 JVM，不触 Context / View / ReadBook / Room）。
 *
 * 先读 68b53f138 实现后写期望，断言全部落在生产真实分支输出上：
 *
 * 一、正文为空 / 分页结果为空 → 空态对象，不抛异常：
 *  - 空章单例 [TextChapter.Companion.emptyTextChapter]：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextChapter.kt:380-387`
 *    （`BookChapter()` 默认空章、`hasBodyContent=false`、`isCompleted=true`）；
 *  - 空页列表取值回落：`getPage(...)` 走 `getOrNull` → null（TextChapter.kt:65-67）、
 *    `lastPage` 走 `lastOrNull` → null（:73）、`pageSize` = 0（:79）、`lastIndex` = -1（:75）、
 *    `getReadLength` 空表 / 负下标回落 0（:171-173）、`getPageIndexByCharIndex` 空表回落 -1（:284-288）、
 *    `getNextPageLength` / `getPrevPageLength` 空表回落 -1（:188-206）、
 *    `getContent` / `getUnRead` 空表拼出空串（:211-230）。
 *
 * 二、分页结果为空 → 页码状态不越界：
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkPageProgressCore.kt:54-57` `pageNumber1`
 *    （总页 ≤ 0 回 0，否则夹取到 [1, totalPages]）；
 *  - `:46-51` `percent`（总页 ≤ 0 回 0，百分比夹回 0..100）；
 *  - `:23-27` `remainingChars`（空清单回 0，越界起点 `coerceIn` 回合法区间）。
 *
 * 三、章节标题 / 时间 / 字数缺失 → 空串或空态占位，不崩、不 NPE：
 *  - `app/src/main/java/io/legado/app/data/entities/BookChapter.kt:42-59`
 *    默认 `title=""`、`tag=null`、`wordCount=null`，缺省构造不触库、不抛 NPE；
 *  - `app/src/main/java/io/legado/app/help/config/ReaderInfoTemplate.kt:3-14`
 *    [ReaderInfoValues] 各展示槽默认空串；`:45-46` `joinNonBlank` 剔空段；
 *    `:52-53` `pagePair`、`:59-61` `chapterPair` 单边空不留邻接 `/`；
 *  - `app/src/main/java/io/legado/app/ui/book/read/page/provider/ChapterTitleParser.kt:11-18`
 *    空标题解析回落 null，不走正则命中、不抛 NPE。
 */
class ReaderEmptyFallbackTest {

    // ---- 一、正文为空：空章单例即空态对象，空页查询回落空 / null，不抛异常 ----

    @Test
    fun `emptyTextChapter 是空章已完成态空页查询回落空不抛异常`() {
        val empty = TextChapter.emptyTextChapter

        assertEquals(-1, empty.position)
        assertEquals(false, empty.hasBodyContent)
        assertTrue(empty.isCompleted)

        // 空页列表：取页 / 末页回落 null，页序与页规模不越界
        assertNull(empty.getPage(0))
        assertNull(empty.lastPage)
        assertEquals(0, empty.pageSize)
        assertEquals(-1, empty.lastIndex)

        // 空正文：拼接 / 未读 / 朗读文本全部回落空串
        assertEquals("", empty.getContent())
        assertEquals("", empty.getUnRead(0))
        assertEquals("", empty.getNeedReadAloud(pageIndex = 0, pageSplit = false, startPos = 0))
    }

    @Test
    fun `无分页章节页查询与长度回落空或空索引不越界`() {
        val chapter = TextChapter(
            chapter = BookChapter(),
            position = 0,
            title = "chapter",
            chaptersSize = 1,
            sameTitleRemoved = false,
            isVip = false,
            isPay = false,
            effectiveReplaceRules = null,
        )

        assertNull(chapter.getPage(0))
        assertNull(chapter.lastPage)
        assertEquals(0, chapter.pageSize)

        // 已读长度：空表 / 负下标回落 0，不按下标取页
        assertEquals(0, chapter.getReadLength(0))
        assertEquals(0, chapter.getReadLength(-1))

        // 字符定位 / 前后页：空表回落 -1，不出界
        assertEquals(-1, chapter.getPageIndexByCharIndex(0))
        assertEquals(-1, chapter.getNextPageLength(0))
        assertEquals(-1, chapter.getPrevPageLength(0))

        assertEquals("", chapter.getContent())
    }

    // ---- 二、分页结果为空：页码 / 进度 / 剩余字数保持零或夹取，不越界 ----

    @Test
    fun `分页结果为空时页码进度剩余字数保持零或夹取不越界`() {
        // 总页 0：1 基页码与进度回落 0，正负越界下标同样回落，不抛下标异常
        assertEquals(0, InkPageProgressCore.pageNumber1(currentIndex0 = 0, totalPages = 0))
        assertEquals(0, InkPageProgressCore.pageNumber1(currentIndex0 = 5, totalPages = 0))
        assertEquals(0, InkPageProgressCore.pageNumber1(currentIndex0 = -3, totalPages = 0))
        assertEquals(0, InkPageProgressCore.percent(currentIndex0 = 0, totalPages = 0))
        assertEquals(0, InkPageProgressCore.percent(currentIndex0 = 9, totalPages = 0))

        // 空清单：剩余字数回落 0；越界起点夹回合法区间，不抛越界
        assertEquals(0, InkPageProgressCore.remainingChars(pageCharSizes = emptyList(), currentIndex0 = 0))
        assertEquals(0, InkPageProgressCore.remainingChars(pageCharSizes = emptyList(), currentIndex0 = 9))
        assertEquals(0, InkPageProgressCore.remainingChars(pageCharSizes = listOf(10, 20), currentIndex0 = 5))

        // 非空对照：夹取与求和口径仍按清单计算，证明空态分支不是恒零兜底
        assertEquals(1, InkPageProgressCore.pageNumber1(currentIndex0 = 0, totalPages = 2))
        assertEquals(0, InkPageProgressCore.percent(currentIndex0 = 0, totalPages = 2))
        assertEquals(100, InkPageProgressCore.percent(currentIndex0 = 1, totalPages = 2))
        assertEquals(20, InkPageProgressCore.remainingChars(pageCharSizes = listOf(10, 20), currentIndex0 = 0))
    }

    // ---- 三、标题 / 时间 / 字数缺失：展示槽回落空串，模板剔空，不崩不 NPE ----

    @Test
    fun `章节标题时间字数缺失构造不崩展示槽回落空串`() {
        // 缺省章：标题空串、更新时间与字数 null，构造不触库、不抛 NPE
        val chapter = BookChapter(title = "", tag = null, wordCount = null)
        assertEquals("", chapter.title)
        assertNull(chapter.tag)
        assertNull(chapter.wordCount)

        // 缺省展示模型：标题 / 时间 / 页码 / 章序等槽位全部回落空串
        val values = ReaderInfoValues()
        assertEquals("", values.bookName)
        assertEquals("", values.chapterTitle)
        assertEquals("", values.time)
        assertEquals("", values.page)
        assertEquals("", values.totalPages)
        assertEquals("", values.chapter)
        assertEquals("", values.totalChapters)

        // 缺标题槽：模板解析不落字、不残留占位符，不抛 NPE
        assertEquals(
            emptyList<ReaderInfoPart>(),
            ReaderInfoTemplate.parse("{章节}", values),
        )

        // 剔空段：全空落空串，相邻分隔符不残留
        assertEquals("", ReaderInfoTemplate.joinNonBlank(listOf("", "", ""), " · "))
        assertEquals("", ReaderInfoTemplate.pagePair(page = "", totalPages = ""))
        assertEquals("", ReaderInfoTemplate.chapterPair(chapter = "", totalChapters = ""))

        // 章节总数缺失或单章：章节位置段整段省略，不留邻接 `/`
        assertEquals("", ReaderInfoTemplate.chapterPair(chapter = "3", totalChapters = ""))
        assertEquals("", ReaderInfoTemplate.chapterPair(chapter = "3", totalChapters = "1"))

        // 空标题经标题解析器回落 null，不走正则命中、不抛 NPE
        assertNull(ChapterTitleParser.split(title = "", enabled = true, isVolume = false))
    }
}
