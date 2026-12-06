package io.legado.app.core.text.layout.atlaspack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字形图集装箱单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①尺寸 ≤0 判 invalid 跳过；②pad 负值钳 0 标 clamped；③超页尺寸判
 * oversize 不进图集；④频率降序、同频按高再按宽再按 id（全序）；⑤同集合不同
 * 输入序结果逐项相同；⑥skyline 下沉新行且任两矩形不交叠；⑦一页放不下开新页；
 * ⑧超 maxPages 标 overflow、已放完整、未放可统计；⑨页宽高 ≤0 判 invalid 返空；
 * ⑩空带不足最小块标 fragmented、空页标 blank 且被剔除；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class AtlasPackTest {

    private fun box(id: String, freq: Int, w: Int, h: Int, pad: Int = 0) =
        GlyphBox.of(id = id, freq = freq, w = w, h = h, pad = pad)

    // —— ① 尺寸 ≤0 判 invalid 跳过 ——

    @Test
    fun `non positive dimensions are invalid and skipped`() {
        val zeroW = box("zeroW", 1, w = 0, h = 20)
        val negH = box("negH", 1, w = 20, h = -5)
        val fit = box("fit", 1, w = 20, h = 20)

        assertTrue(zeroW.invalid)
        assertTrue(negH.invalid)
        assertFalse(fit.invalid)

        val pack = Skyline.pack(listOf(fit, zeroW, negH), pageW = 100, pageH = 100, maxPages = 2)
        assertEquals(1, pack.placements.size)
        assertEquals(2, pack.invalid.size)
        assertEquals("fit", pack.placements.first().box.id)
    }

    // —— ② pad 负值钳 0 标 clamped ——

    @Test
    fun `negative pad clamps to zero and flags clamped`() {
        val g = box("g", 1, w = 20, h = 30, pad = -4)
        assertTrue(g.clamped)
        assertEquals(0, g.pad)
        assertEquals(20, g.paddedW)
        assertEquals(30, g.paddedH)

        val safe = box("safe", 1, w = 20, h = 30, pad = 2)
        assertFalse(safe.clamped)
        assertEquals(2, safe.pad)
        assertEquals(24, safe.paddedW)
        assertEquals(34, safe.paddedH)
    }

    // —— ③ 超页尺寸判 oversize 不进图集 ——

    @Test
    fun `glyphs larger than page are oversize and excluded`() {
        val wide = box("wide", 1, w = 101, h = 10)
        val tall = box("tall", 1, w = 10, h = 101)
        val fit = box("fit", 1, w = 50, h = 50)

        assertTrue(wide.oversize(100, 100))
        assertTrue(tall.oversize(100, 100))
        assertFalse(fit.oversize(100, 100))

        val pack = Skyline.pack(listOf(fit, wide, tall), pageW = 100, pageH = 100, maxPages = 2)
        assertEquals(1, pack.placements.size)
        assertEquals(2, pack.oversize.size)
        assertEquals(setOf("wide", "tall"), pack.oversize.map { it.id }.toSet())
    }

    // —— ④ 频率降序、同频按高再按宽再按 id（全序） ——

    @Test
    fun `order is freq desc then height desc then width desc then id asc`() {
        val src = listOf(
            box("low-hi", 1, w = 10, h = 50),
            box("same-tall", 5, w = 10, h = 60),
            box("same-wide", 5, w = 40, h = 30),
            box("same-narrow", 5, w = 20, h = 30),
            box("tie-b", 9, w = 20, h = 20),
            box("tie-a", 9, w = 20, h = 20),
        )
        val ids = Order.order(src).map { it.id }
        assertEquals(
            listOf("tie-a", "tie-b", "same-tall", "same-wide", "same-narrow", "low-hi"),
            ids,
        )
    }

    // —— ⑤ 同集合不同输入顺序结果逐项相同 ——

    @Test
    fun `order result is identical across input permutations`() {
        val src = listOf(
            box("a", 3, w = 12, h = 18),
            box("b", 5, w = 20, h = 12),
            box("c", 5, w = 12, h = 18),
            box("d", 1, w = 30, h = 30),
            box("e", 3, w = 12, h = 18),
            box("f", 7, w = 8, h = 8),
        )
        val forward = Order.order(src).map { it.id }
        val reversed = Order.order(src.reversed()).map { it.id }
        val permuted = Order.order(listOf(src[3], src[0], src[5], src[2], src[4], src[1])).map { it.id }
        assertEquals(forward, reversed)
        assertEquals(forward, permuted)
    }

    // —— ⑥ 下沉新行不重叠：任两字形矩形不交叠 ——

    @Test
    fun `placed rectangles never overlap on the same page`() {
        val src = listOf(
            box("a", 1, w = 30, h = 30),
            box("b", 1, w = 30, h = 30),
            box("c", 1, w = 25, h = 35),
            box("d", 1, w = 25, h = 35),
            box("e", 1, w = 40, h = 20),
            box("f", 1, w = 40, h = 20),
            box("g", 1, w = 20, h = 20),
        )
        val pack = Skyline.pack(src, pageW = 120, pageH = 120, maxPages = 3)
        assertTrue(pack.placements.size > 1)

        val byPage = pack.placements.groupBy { it.page }
        for (items in byPage.values) {
            for (i in items.indices) {
                val p = items[i]
                assertTrue(p.x >= 0 && p.y >= 0)
                for (j in i + 1 until items.size) {
                    val q = items[j]
                    val overlapX = p.x < q.x + q.w && q.x < p.x + p.w
                    val overlapY = p.y < q.y + q.h && q.y < p.y + p.h
                    assertFalse("${p.box.id} 与 ${q.box.id} 交叠", overlapX && overlapY)
                }
            }
        }
    }

    // —— ⑦ 一页放不下开新页 ——

    @Test
    fun `opening a new page when current page cannot fit`() {
        val src = listOf(box("a", 1, 40, 40), box("b", 1, 40, 40), box("c", 1, 40, 40))
        val pack = Skyline.pack(src, pageW = 60, pageH = 60, maxPages = 3)
        assertEquals(3, pack.placements.size)
        assertEquals(3, pack.pages)
        assertEquals(setOf(0, 1, 2), pack.placements.map { it.page }.toSet())
    }

    // —— ⑧ 超 maxPages 标 overflow，已放完整、未放可统计 ——

    @Test
    fun `overflow flags recorded and unplaced count stays countable`() {
        val src = (1..5).map { box("g$it", 1, 20, 20) }
        val pack = Skyline.pack(src, pageW = 50, pageH = 50, maxPages = 1)
        assertTrue(pack.overflow)
        assertTrue(pack.unplaced.isNotEmpty())
        // 输入守恒：已放 + 未放 = 输入总数（本批无 invalid / oversize）。
        assertEquals(src.size, pack.placements.size + pack.unplaced.size)
        assertEquals(1, pack.pages)
    }

    // —— ⑨ 页宽高 ≤0 判 invalid 返空 ——

    @Test
    fun `non positive page dimensions return empty invalid result`() {
        val src = listOf(box("a", 1, 20, 20), box("b", 1, 20, 20))
        for ((w, h) in listOf(0 to 100, 100 to 0, -3 to 100, 100 to -1, 0 to 0)) {
            val pack = Skyline.pack(src, pageW = w, pageH = h, maxPages = 2)
            assertTrue(pack.invalidPage)
            assertTrue(pack.placements.isEmpty())
            assertTrue(pack.unplaced.isEmpty())
            assertEquals(0, pack.pages)
        }
    }

    // —— ⑩ 空带不足最小块标 fragmented；空页标 blank 且被剔除 ——

    @Test
    fun `thin band flags fragmented and blank pages are dropped`() {
        val g = box("g", 1, w = 97, h = 100)
        val slim = Placement(box = g, page = 0, x = 0, y = 0, w = 97, h = 100)
        val frag = Frag.frag(
            placements = listOf(slim),
            pageW = 100,
            pageH = 100,
            pageCount = 2,
            pending = 1,
        )
        assertEquals(1, frag.blank)
        assertEquals(1, frag.fragmented)
        assertEquals(3, frag.pages.first().freeBandW)
        assertTrue(frag.pages.first().fragmented)
        // 空页 1 不进结果列表，不留空页占页号。
        assertEquals(listOf(0), frag.pages.map { it.page })

        // 余缝 ≥4px：不判碎片。
        val wide = box("wide", 1, w = 96, h = 100)
        val loose = Frag.frag(
            placements = listOf(Placement(wide, 0, 0, 0, 96, 100)),
            pageW = 100,
            pageH = 100,
            pageCount = 1,
            pending = 1,
        )
        assertFalse(loose.pages.first().fragmented)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val glyphs = listOf(
            box("a", 10, 20, 20),
            box("b", 1, 0, 20),
            box("c", 1, 20, 20, pad = -2),
            box("d", 1, 101, 10),
            box("e", 1, 20, 20),
            box("f", 1, 20, 20),
            box("g", 1, 20, 20),
        )
        val pageW = 50
        val pageH = 50

        val stats = AtlasStats()
        for (g in glyphs) stats.recordGlyph(g, pageW, pageH)

        val pack = Skyline.pack(Order.order(glyphs), pageW, pageH, maxPages = 1)
        stats.recordPack(pack)

        val frag = Frag.frag(pack.placements, pageW, pageH, pack.pages, pending = pack.unplaced.size)
        stats.recordFrag(frag)

        val snap = stats.snapshot()
        assertEquals(7, snap.glyphCount)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.clamped)
        assertEquals(1, snap.oversize)
        assertEquals(1, snap.overflow)
        assertEquals(0, snap.fragmented)
        assertEquals(0, snap.blank)
        assertEquals(1, snap.pageCount)
        assertEquals(4, snap.firstPageGlyphs)
        // 已放 4 个 20×20：面积 1600 / 页面积 2500 = 0.64。
        assertEquals(0.64, snap.avgOccupancy, 1e-9)
        assertNull(snap.worstFragmentPage)

        assertEquals(AtlasStats.EMPTY, AtlasStats().snapshot())
    }
}
