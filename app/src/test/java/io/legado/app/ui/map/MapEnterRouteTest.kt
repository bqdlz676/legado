package io.legado.app.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * MAP-ENTER-01 入景路由契约单测（纯 JVM，不引 Android / Compose 运行时）。
 *
 * 覆盖：intent 分量缺省 / 非法回落、bookKey 解析收口、回原文 route 参数携带章节与引文、
 * 入景请求固定沙盘 + 本书地理专题。阅读页回跳的真实落点归阅读线交接，本单不测 Activity 跳转。
 */
class MapEnterRouteTest {

    @Test
    fun `缺省分量回落 null 且默认成图不抛`() {
        val request = MapShellEntry.resolve()
        assertNull(request.bookKey)
        assertNull(request.chapter)
        assertNull(request.placeId)
        // 缺省专题 NONE + 中国分区 → 默认沙盘，保证不白屏。
        assertEquals(MapMode.SANDBOX, request.view)
        assertEquals(MapShellEntry.Subject.NONE, request.subject)
    }

    @Test
    fun `非法 bookKey 回落 null 合法文件名保留`() {
        val illegal = listOf("", "   ", "../honglou", "/abs.json", "sub/honglou", "..")
        illegal.forEach { raw ->
            val request = MapShellEntry.resolve(bookKey = raw)
            assertNull("bookKey=$raw 应收口为 null", request.bookKey)
        }
        assertEquals("honglou", MapShellEntry.resolve(bookKey = "honglou").bookKey)
        assertEquals("honglou-2", MapShellEntry.resolve(bookKey = "  honglou-2  ").bookKey)
    }

    @Test
    fun `章节与地点标量空白回落 null 有效值原样保留`() {
        listOf("", "  ", null).forEach { raw ->
            val request = MapShellEntry.resolve(chapter = raw, placeId = raw)
            assertNull("chapter=$raw 应为 null", request.chapter)
            assertNull("placeId=$raw 应为 null", request.placeId)
        }
        val kept = MapShellEntry.resolve(chapter = "17", placeId = "p_daguanyuan")
        assertEquals("17", kept.chapter)
        assertEquals("p_daguanyuan", kept.placeId)
    }

    @Test
    fun `回原文 route 携带地点章节与原典引文`() {
        val route = MapShellEntry.SourceReturnRoute(
            placeId = "p_daguanyuan",
            sourceChapter = 17,
            sourceQuote = "大观园试才题对额",
        )
        assertEquals("p_daguanyuan", route.placeId)
        assertEquals(17, route.sourceChapter)
        assertEquals("大观园试才题对额", route.sourceQuote)

        val empty = MapShellEntry.SourceReturnRoute(placeId = "p_xiao", sourceChapter = null, sourceQuote = null)
        assertEquals("p_xiao", empty.placeId)
        assertNull(empty.sourceChapter)
        assertNull(empty.sourceQuote)
    }

    @Test
    fun `入景请求固定沙盘视图与本书地理专题`() {
        // 与 MapShellLaunch.launchBookScene 对齐：视图沙盘、专题 BOOK_PLACES，分量随行。
        val request = MapShellEntry.resolve(
            view = MapMode.SANDBOX.name,
            subject = MapShellEntry.Subject.BOOK_PLACES.name,
            bookKey = "honglou",
            chapter = "17",
            placeId = "p_daguanyuan",
        )
        assertEquals(MapMode.SANDBOX, request.view)
        assertEquals(MapShellEntry.Subject.BOOK_PLACES, request.subject)
        assertEquals("honglou", request.bookKey)
        assertEquals("17", request.chapter)
        assertEquals("p_daguanyuan", request.placeId)
    }
}
