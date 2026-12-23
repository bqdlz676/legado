package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkFootnoteRoute] 单测（A7）：点锚点开注释 / 跨页定位 / 回跳 / 自证不跳错页。
 *
 * 端口用假实现，全部内存态；路由本身不持 View / Context，可纯 JVM 跑。
 */
class InkFootnoteRouteTest {

    private class FakePort(
        val pages: List<String>,
        var chapterIndex: Int = 0,
        var pageIndex: Int = 0,
    ) : InkFootnotePort {

        /** 页字数：除末页外各页含行尾换行，与 `getContent()` 拼接口径一致。 */
        val sizes: List<Int> = pages.mapIndexed { i, text ->
            if (i < pages.lastIndex) text.length + 1 else text.length
        }

        val starts: List<Int> = sizes.runningFold(0) { acc, size -> acc + size }.dropLast(1)

        var opened: String? = null
        var register: List<FootnoteEntry> = emptyList()
        val jumps = ArrayList<Pair<Int, Int>>()

        override fun registerFootnotes(entries: List<FootnoteEntry>) {
            register = entries
            // 对齐 InkFootnoteState.replace 语义：登记表里没有当前打开的条目 → 面板回落隐藏。
            val id = opened
            if (id != null && entries.none { it.id == id }) opened = null
        }

        override fun openFootnote(id: String) {
            opened = id
        }

        override fun closeFootnote() {
            opened = null
        }

        override fun panelState(): FootnoteState {
            val id = opened ?: return FootnoteState.Hidden
            val entry = register.firstOrNull { it.id == id } ?: return FootnoteState.Hidden
            return FootnoteState.Opened(entry)
        }

        override fun currentChapterIndex(): Int = chapterIndex

        override fun currentPageIndex(): Int = pageIndex

        override fun pageCharSizes(): List<Int> = sizes

        override fun pageChapterStart(index: Int): Int = starts.getOrElse(index) { 0 }

        override fun pageText(index: Int): String? = pages.getOrNull(index)

        override fun openChapter(chapterIndex: Int, chapterPos: Int) {
            jumps.add(chapterIndex to chapterPos)
        }
    }

    private fun crossPagePort(): FakePort = FakePort(
        pages = listOf(
            "第一段提到月色[1]。",
            "注1：月色即月光，见《文选》。",
            "第二页之后的正文。",
        ),
    )

    private fun offsetOfAnchor(route: InkFootnoteRoute, id: String): Int =
        route.index.refSpans.first { it.id == id }.start

    @Test
    fun `章稳定后回灌登记表`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))
        assertEquals(listOf("1"), port.register.map { it.id })
        assertEquals(listOf("1"), route.index.entries.map { it.id })
    }

    @Test
    fun `点中上标跨页定位：先记回跳再跳注文页再开面板`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))

        val consumed = route.onTapChar(offsetOfAnchor(route, "1"))

        assertTrue(consumed)
        assertEquals("1", port.opened)
        assertEquals(listOf(0 to port.pageChapterStart(1)), port.jumps)
        assertEquals(FootnoteBackTarget(0, port.pageChapterStart(0)), route.backTarget)
    }

    @Test
    fun `回跳回到点锚点前的页并关面板`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))
        route.onTapChar(offsetOfAnchor(route, "1"))

        assertTrue(route.back())
        assertEquals(listOf(0 to port.pageChapterStart(1), 0 to port.pageChapterStart(0)), port.jumps)
        assertNull(port.opened)
        assertNull(route.backTarget)
        assertFalse("无回跳目标时不得假装成功", route.back())
    }

    @Test
    fun `点正文普通字不吞点击`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))

        assertFalse(route.onTapChar(0))
        assertNull(port.opened)
        assertTrue(port.jumps.isEmpty())
    }

    @Test
    fun `未建索引时点任何位置都不吞`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        assertFalse(route.onTapChar(0))
        assertNull(port.opened)
    }

    @Test
    fun `目标页自证不过时只开面板不跳错页`() {
        val port = FakePort(
            pages = listOf(
                "第一段提到月色[1]。",
                // 页文本与章文本口径错位：上标页之后这一页并不含注文。
                "游离正文，与注文无关。",
            ),
        )
        val route = InkFootnoteRoute(port)
        // 章文本按「注文在第二章段」喂入，页文本却对不上 → 自证必须拦下跳页。
        route.onChapterSettled("第一段提到月色[1]。\n注1：月色即月光，见《文选》。")

        assertTrue(route.onTapChar(offsetOfAnchor(route, "1")))
        assertEquals("1", port.opened)
        assertTrue("自证失败必须不跳页", port.jumps.isEmpty())
        assertNull(route.backTarget)
    }

    @Test
    fun `上标与注文同页时只开面板不跳页`() {
        val port = FakePort(
            pages = listOf(
                "月色[1]。\n注1：月色即月光。",
            ),
        )
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))

        assertTrue(route.onTapChar(offsetOfAnchor(route, "1")))
        assertEquals("1", port.opened)
        assertTrue(port.jumps.isEmpty())
        assertNull(route.backTarget)
    }

    @Test
    fun `关面板时若曾跨页则一并回正文原位`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))
        route.onTapChar(offsetOfAnchor(route, "1"))
        assertEquals("1", port.opened)

        route.close()

        assertNull("关 = 收摊：面板关掉", port.opened)
        assertNull("关 = 收摊：回跳目标不留残", route.backTarget)
        assertEquals(
            listOf(0 to port.pageChapterStart(1), 0 to port.pageChapterStart(0)),
            port.jumps,
        )
    }

    @Test
    fun `同页关闭只关面板不跳页`() {
        val port = FakePort(pages = listOf("月色[1]。\n注1：月色即月光。"))
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))
        route.onTapChar(offsetOfAnchor(route, "1"))

        route.close()

        assertNull(port.opened)
        assertTrue("同页关面板不该动页码", port.jumps.isEmpty())
    }

    @Test
    fun `换章后作废回跳目标并关掉旧章条目面板`() {
        val port = crossPagePort()
        val route = InkFootnoteRoute(port)
        route.onChapterSettled(port.pages.joinToString("\n"))
        route.onTapChar(offsetOfAnchor(route, "1"))
        assertEquals("1", port.opened)

        port.chapterIndex = 1
        route.onChapterSettled("新章正文，无注文段。")

        assertNull(route.backTarget)
        assertNull("旧章条目不在新章 → 关面板", port.opened)
        assertTrue(port.register.isEmpty())
    }
}
