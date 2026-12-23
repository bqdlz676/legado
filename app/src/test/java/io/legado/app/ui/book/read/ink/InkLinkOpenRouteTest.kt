package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkLinkOpenRoute] 单测（B1/B2/B3/B4 编排 + 不吞普通点击 + 越界夹取 + 外链失败兜底）。
 * 端口假实现、全内存态，路由不持 View / Context，纯 JVM 跑。
 */
class InkLinkOpenRouteTest {

    private class FakePort(
        var chapterIndex: Int = 0,
        var chapterCount: Int = 5,
        val chapterRefs: Map<String, Int> = emptyMap(),
        val anchors: Map<String, Int> = emptyMap(),
        var externalOk: Boolean = true,
        val targets: List<InkMediaTarget> = emptyList(),
    ) : InkLinkPort {

        val jumps = ArrayList<Pair<Int, Int>>()
        val externals = ArrayList<String>()
        val messages = ArrayList<String>()
        val defers = ArrayList<String>()

        override fun hitTransform(): InkHitTransform =
            InkHitTransform(
                scale = 1f,
                contentWidth = 1000f,
                contentHeight = 1600f,
            )

        override fun pageLinkTargets(): List<InkMediaTarget> = targets

        override fun currentChapterIndex(): Int = chapterIndex

        override fun chapterCount(): Int = chapterCount

        override fun chapterIndexForRef(ref: String): Int? = chapterRefs[ref]

        override fun anchorCharPos(ref: String): Int? = anchors[ref]

        override fun openChapter(chapterIndex: Int, chapterPos: Int) {
            jumps.add(chapterIndex to chapterPos)
        }

        override fun openExternal(url: String): Boolean {
            externals.add(url)
            return externalOk
        }

        override fun showMessage(messageKey: String) {
            messages.add(messageKey)
        }

        override fun deferToFootnote(id: String) {
            defers.add(id)
        }
    }

    private fun linkTarget(url: String, left: Float = 100f, top: Float = 200f): InkMediaTarget =
        InkMediaTarget(
            kind = InkMediaKind.Link,
            rect = InkMediaRect(left, top, left + 300f, top + 80f),
            linkUrl = url,
        )

    @Test
    fun `点中内部章链接 跳目标章章首`() {
        val port = FakePort(
            chapterRefs = mapOf("legado://chapter/2" to 2),
            targets = listOf(linkTarget("legado://chapter/2")),
        )
        val route = InkLinkOpenRoute(port)

        val consumed = route.onTapLink(250f, 240f)

        assertTrue(consumed)
        assertEquals(listOf(2 to 0), port.jumps)
        assertTrue(port.externals.isEmpty())
        assertTrue(port.messages.isEmpty())
    }

    @Test
    fun `外链成功交外部通道 不出兜底提示`() {
        val port = FakePort(targets = listOf(linkTarget("https://example.com/a")))
        val route = InkLinkOpenRoute(port)

        val consumed = route.openUrl("https://example.com/a")

        assertTrue(consumed)
        assertEquals(listOf("https://example.com/a"), port.externals)
        assertTrue(port.messages.isEmpty())
        assertTrue(port.jumps.isEmpty())
    }

    @Test
    fun `外链失败出兜底提示 仍吞点击`() {
        val port = FakePort(externalOk = false)
        val route = InkLinkOpenRoute(port)

        val consumed = route.openUrl("https://example.com/b")

        assertTrue(consumed)
        assertEquals(listOf("https://example.com/b"), port.externals)
        assertEquals(listOf(InkLinkOpenCore.MSG_EXTERNAL_FAILED), port.messages)
    }

    @Test
    fun `空白链接不吞点击 无副作用`() {
        val port = FakePort(targets = listOf(linkTarget("https://example.com/a")))
        val route = InkLinkOpenRoute(port)

        assertFalse(route.openUrl(null))
        assertFalse(route.openUrl("   "))

        assertTrue(port.jumps.isEmpty())
        assertTrue(port.externals.isEmpty())
        assertTrue(port.messages.isEmpty())
        assertTrue(port.defers.isEmpty())
    }

    @Test
    fun `章内锚点定位到字符位`() {
        val port = FakePort(
            chapterIndex = 1,
            anchors = mapOf("ref-1" to 42),
            targets = listOf(linkTarget("#ref-1")),
        )
        val route = InkLinkOpenRoute(port)

        val consumed = route.onTapLink(250f, 240f)

        assertTrue(consumed)
        assertEquals(listOf(1 to 42), port.jumps)
        assertTrue(port.externals.isEmpty())
    }

    @Test
    fun `脚注引用转交脚注批次 不开章`() {
        val port = FakePort(targets = listOf(linkTarget("footnote:1")))
        val route = InkLinkOpenRoute(port)

        val consumed = route.onTapLink(250f, 240f)

        assertTrue(consumed)
        assertEquals(listOf("1"), port.defers)
        assertTrue(port.jumps.isEmpty())
        assertTrue(port.externals.isEmpty())
    }

    @Test
    fun `点空白不吞点击 不开章不开外链`() {
        val port = FakePort(targets = listOf(linkTarget("https://example.com/a", 100f, 200f)))
        val route = InkLinkOpenRoute(port)

        assertFalse(route.onTapLink(900f, 1500f))

        assertTrue(port.jumps.isEmpty())
        assertTrue(port.externals.isEmpty())
        assertTrue(port.messages.isEmpty())
    }

    @Test
    fun `内部章未匹配 不吞点击 出章未找到提示`() {
        val port = FakePort(chapterRefs = emptyMap())
        val route = InkLinkOpenRoute(port)

        val consumed = route.openUrl("legado://chapter/缺失章")

        assertFalse(consumed)
        assertTrue(port.jumps.isEmpty())
        assertEquals(listOf(InkLinkOpenCore.MSG_CHAPTER_NOT_FOUND), port.messages)
    }

    @Test
    fun `内部章越界经路由夹取末章`() {
        val port = FakePort(
            chapterCount = 5,
            chapterRefs = mapOf("legado://chapter/99" to 99),
            targets = listOf(linkTarget("legado://chapter/99")),
        )
        val route = InkLinkOpenRoute(port)

        val consumed = route.onTapLink(250f, 240f)

        assertTrue(consumed)
        assertEquals(listOf(4 to 0), port.jumps)
    }

    @Test
    fun `锚点未定位 不吞点击 出锚点未找到提示`() {
        val port = FakePort(anchors = emptyMap())
        val route = InkLinkOpenRoute(port)

        val consumed = route.openUrl("#missing")

        assertFalse(consumed)
        assertTrue(port.jumps.isEmpty())
        assertEquals(listOf(InkLinkOpenCore.MSG_ANCHOR_NOT_FOUND), port.messages)
    }

    @Test
    fun `页面无链接目标不吞点击`() {
        val port = FakePort(targets = emptyList())
        val route = InkLinkOpenRoute(port)

        assertFalse(route.onTapLink(250f, 240f))
        assertTrue(port.jumps.isEmpty())
        assertTrue(port.externals.isEmpty())
    }
}
