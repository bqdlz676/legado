package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkImageHitRoute] 单测（C1 点图开图集 / C2 回原位，跨章两段式）：
 * 端口假实现、全内存态，路由不持 View / Context，纯 JVM 跑。
 */
class InkImageHitRouteTest {

    private class FakePort(
        var chapterIndex: Int = 0,
        var pageIndex: Int = 0,
        var chapterPos: Int = 20,
        val refs: List<InkImageRef> = emptyList(),
        val targets: List<InkMediaTarget> = emptyList(),
        val chapterSize: Int = 5,
        val pageCounts: Map<Int, Int> = mapOf(0 to 3, 1 to 3, 2 to 3),
    ) : InkGalleryPort {

        val jumps = ArrayList<Pair<Int, Int>>()

        override fun hitTransform(): InkHitTransform =
            InkHitTransform(
                scale = 1f,
                contentWidth = 1000f,
                contentHeight = 1600f,
            )

        override fun pageImageTargets(): List<InkMediaTarget> = targets

        override fun chapterImageRefs(): List<InkImageRef> = refs

        override fun currentChapterIndex(): Int = chapterIndex

        override fun currentPageIndex(): Int = pageIndex

        override fun currentChapterPos(): Int = chapterPos

        override fun chapterCount(): Int = chapterSize

        override fun pageCount(chapterIndex: Int): Int = pageCounts[chapterIndex] ?: 0

        override fun openChapter(chapterIndex: Int, chapterPos: Int) {
            jumps.add(chapterIndex to chapterPos)
        }
    }

    private fun imageTarget(src: String, left: Float = 100f, top: Float = 200f): InkMediaTarget =
        InkMediaTarget(
            kind = InkMediaKind.Image,
            rect = InkMediaRect(left, top, left + 300f, top + 200f),
            src = src,
        )

    @Test
    fun `点中正文图开图集并记下原位`() {
        val port = FakePort(
            refs = listOf(InkImageRef("img-0.png"), InkImageRef("img-1.png")),
            targets = listOf(imageTarget("img-1.png", 100f, 200f)),
        )
        val route = InkImageHitRoute(port)

        val consumed = route.onTapImage(250f, 300f)

        assertTrue(consumed)
        assertTrue(route.gallery.visible)
        assertEquals(1, route.gallery.position)
        assertEquals(GalleryOrigin(0, 0, 20), route.origin)
        assertTrue(port.jumps.isEmpty())
        assertNull(route.pending)
    }

    @Test
    fun `点空白不吞点击 图集不开`() {
        val port = FakePort(targets = listOf(imageTarget("img-0.png", 100f, 200f)))
        val route = InkImageHitRoute(port)

        assertFalse(route.onTapImage(900f, 1500f))

        assertFalse(route.gallery.visible)
        assertNull(route.origin)
        assertTrue(port.jumps.isEmpty())
    }

    @Test
    fun `越界坐标不吞点击`() {
        val port = FakePort(targets = listOf(imageTarget("img-0.png")))
        val route = InkImageHitRoute(port)

        assertFalse(route.onTapImage(-50f, -50f))
        assertFalse(route.onTapImage(5000f, 5000f))
        assertNull(route.origin)
    }

    @Test
    fun `非图片种类目标不吞点击`() {
        val link = InkMediaTarget(
            InkMediaKind.Link,
            InkMediaRect(100f, 100f, 400f, 200f),
            linkUrl = "https://example.com",
        )
        val port = FakePort(targets = listOf(link))
        val route = InkImageHitRoute(port)

        assertFalse(route.onTapImage(250f, 150f))
        assertFalse(route.gallery.visible)
        assertNull(route.origin)
    }

    @Test
    fun `章图集为空不弹空图集`() {
        val port = FakePort(refs = emptyList(), targets = listOf(imageTarget("img-0.png")))
        val route = InkImageHitRoute(port)

        assertFalse(route.onTapImage(250f, 300f))
        assertFalse(route.gallery.visible)
        assertNull(route.origin)
    }

    @Test
    fun `src 空白不吞点击`() {
        val blank = InkMediaTarget(
            InkMediaKind.Image,
            InkMediaRect(100f, 100f, 400f, 200f),
            src = "   ",
        )
        val port = FakePort(
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(blank),
        )
        val route = InkImageHitRoute(port)

        assertFalse(route.onTapImage(250f, 150f))
        assertNull(route.origin)
    }

    @Test
    fun `末图序号夹取到末张 末张不再翻页`() {
        val refs = (0 until 3).map { InkImageRef("img-$it.png") }
        val port = FakePort(refs = refs, targets = listOf(imageTarget("img-2.png")))
        val route = InkImageHitRoute(port)
        route.onTapImage(250f, 300f)

        assertEquals(2, route.gallery.position)
        assertFalse(route.gallery.hasNext)
        assertFalse(route.gallery.next())
        assertEquals(2, route.gallery.position)
    }

    @Test
    fun `跨章两段式 先到章首登记待命 章到命中补第二段 原位清空`() {
        val port = FakePort(
            chapterIndex = 1,
            pageIndex = 2,
            chapterPos = 30,
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
        )
        val route = InkImageHitRoute(port)
        assertTrue(route.onTapImage(250f, 300f))

        // 读者在图集期间正文已落到第 0 章第 0 页。
        port.chapterIndex = 0
        port.pageIndex = 0

        assertTrue(route.dismiss())
        // 第一段：登记待命目标，开章到章首（第 0 页），不直接落原位页。
        assertEquals(listOf(1 to 0), port.jumps)
        assertEquals(GalleryReturnPending(1, 30), route.pending)
        assertFalse(route.gallery.visible)
        assertNull(route.origin)

        // 章真正切到第 1 章：命中即清，第二段落回原位位。
        port.chapterIndex = 1
        route.onChapterSettled()
        assertEquals(listOf(1 to 0, 1 to 30), port.jumps)
        assertNull(route.pending)

        // 待命已清：再稳定回源不重复出跳。
        route.onChapterSettled()
        assertEquals(listOf(1 to 0, 1 to 30), port.jumps)

        assertFalse("回跳目标已清空，第二次 dismiss 不得假装成功", route.dismiss())
    }

    @Test
    fun `章号不符不跳 待命保留到目标章到达`() {
        val port = FakePort(
            chapterIndex = 1,
            pageIndex = 2,
            chapterPos = 30,
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
        )
        val route = InkImageHitRoute(port)
        route.onTapImage(250f, 300f)
        port.chapterIndex = 0
        port.pageIndex = 0
        assertTrue(route.dismiss())
        assertEquals(listOf(1 to 0), port.jumps)

        // 章还没到目标章：不出跳，待命保留不动。
        port.chapterIndex = 0
        route.onChapterSettled()
        assertEquals(listOf(1 to 0), port.jumps)
        assertEquals(GalleryReturnPending(1, 30), route.pending)

        // 目标章到达后再比：命中出第二段。
        port.chapterIndex = 1
        route.onChapterSettled()
        assertEquals(listOf(1 to 0, 1 to 30), port.jumps)
        assertNull(route.pending)
    }

    @Test
    fun `跨页同章不登记待命 一次 openChapter 回原位页`() {
        val port = FakePort(
            chapterIndex = 0,
            pageIndex = 0,
            chapterPos = 20,
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
        )
        val route = InkImageHitRoute(port)
        route.onTapImage(250f, 300f)

        // 同章翻到第 2 页。
        port.pageIndex = 2
        port.chapterPos = 60

        assertTrue(route.dismiss())
        assertEquals(listOf(0 to 20), port.jumps)
        assertNull(route.pending)
        assertFalse(route.gallery.visible)
    }

    @Test
    fun `同页关闭只收摊不跳页`() {
        val port = FakePort(
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
        )
        val route = InkImageHitRoute(port)
        route.onTapImage(250f, 300f)

        assertTrue(route.dismiss())
        assertTrue("同页关闭不该动页码", port.jumps.isEmpty())
        assertFalse(route.gallery.visible)
        assertNull(route.origin)
        assertNull(route.pending)
    }

    @Test
    fun `连续两次打开图集 待命只保留最后一次`() {
        val port = FakePort(
            chapterIndex = 1,
            pageIndex = 2,
            chapterPos = 30,
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
        )
        val route = InkImageHitRoute(port)
        // 第一次图集 + 回跳：待命 A（第 1 章，位 30）。
        route.onTapImage(250f, 300f)
        port.chapterIndex = 0
        route.dismiss()
        assertEquals(GalleryReturnPending(1, 30), route.pending)

        // 第二次图集覆盖原位：待命 B（第 2 章，位 42）覆盖 A。
        port.chapterIndex = 2
        port.pageIndex = 1
        port.chapterPos = 42
        route.onTapImage(250f, 300f)
        port.chapterIndex = 0
        route.dismiss()
        assertEquals(GalleryReturnPending(2, 42), route.pending)

        // 章到第 2 章：B 第二段落原位；A 的待命目标（第二段 1→30）被覆盖不残留。
        // 两段式口径：A 收摊时第一段已出 (1,0) 到章首，跳转记录按发生顺序保留；覆盖只作废待命，
        // 不回滚已发出的第一段导航。
        port.chapterIndex = 2
        route.onChapterSettled()
        assertEquals(listOf(1 to 0, 2 to 0, 2 to 42), port.jumps)
        assertFalse(port.jumps.contains(1 to 30))
        assertNull(route.pending)
    }

    @Test
    fun `待命未清时用户翻页作废 不出跳`() {
        val port = FakePort(
            chapterIndex = 1,
            pageIndex = 2,
            chapterPos = 30,
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
        )
        val route = InkImageHitRoute(port)
        route.onTapImage(250f, 300f)
        port.chapterIndex = 0
        route.dismiss()
        assertEquals(GalleryReturnPending(1, 30), route.pending)

        // 用户自己翻页 / 进度跳转：主动作废待命。
        route.invalidatePending()
        assertNull(route.pending)

        // 作废后稳定回源：不出跳。
        port.chapterIndex = 1
        route.onChapterSettled()
        assertEquals(listOf(1 to 0), port.jumps)
    }

    @Test
    fun `目标章页数为零按章首降级 两段式仍落到原位位`() {
        val port = FakePort(
            chapterIndex = 1,
            pageIndex = 2,
            chapterPos = 30,
            refs = listOf(InkImageRef("img-0.png")),
            targets = listOf(imageTarget("img-0.png")),
            // 所有章页表都拿不到（未加载 / 非邻章）→ pageCount 全 0。
            pageCounts = emptyMap(),
        )
        val route = InkImageHitRoute(port)
        route.onTapImage(250f, 300f)
        port.chapterIndex = 0
        port.pageIndex = 0

        assertTrue(route.dismiss())
        // 降级：第一段仍到章首（第 0 页）。
        assertEquals(listOf(1 to 0), port.jumps)
        assertEquals(GalleryReturnPending(1, 30), route.pending)

        port.chapterIndex = 1
        route.onChapterSettled()
        assertEquals(listOf(1 to 0, 1 to 30), port.jumps)
        assertNull(route.pending)
    }
}
