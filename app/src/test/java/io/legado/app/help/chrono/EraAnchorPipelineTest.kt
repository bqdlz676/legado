package io.legado.app.help.chrono

import io.legado.app.help.place.PlaceGeo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 三段流水线验收（切片-05 · 纪年锚定 → 同名分朝代 → 地图出口）：
 *  - 书名 / 正文锚定公元年区间；锚不到明示「年代未定」；
 *  - 区间锚定下同名按年代命中优先，其余同名进候选一键切换；
 *  - Tier1 画点，Tier2 画点且带考证出处，Tier3 只画色块绝不画点；
 *  - 候选为空 / 锚定全出区间两类边界各有分流原因与文案出口。
 */
class EraAnchorPipelineTest {

    @Before
    fun setUp() {
        ChronoPlaces.resetForTest()
        ContextAnchor.reset()
    }

    @Test
    fun `zuozhuan book title anchors spring autumn range -722 to -453`() {
        val r = EraAnchor.anchor("", bookTitle = "春秋左传")
        assertTrue(r.anchored)
        assertEquals(-722, r.range?.first)
        assertEquals(-453, r.range?.last)
        assertEquals("春秋", r.era)
    }

    @Test
    fun `blank text and unknown title yields unknown with explicit label`() {
        val r = EraAnchor.anchor("", bookTitle = "")
        assertFalse(r.anchored)
        assertNull(r.year)
        assertNull(r.range)
        assertEquals("年代未定", r.displayLabel)
    }

    @Test
    fun `prince era text anchors fixed spring autumn year`() {
        val r = EraAnchor.anchor("隐公元年", knownState = "鲁")
        assertTrue(r.anchored)
        assertEquals(-722, r.year)
        assertEquals("春秋", r.era)
    }

    @Test
    fun `range anchor resolves spring autumn jin and keeps other same names`() {
        val r = EraAnchor.anchor("", bookTitle = "左传")
        assertNotNull(r.range)
        val res = ChronoPlaces.resolve("晋", range = r.range)
        assertTrue(res.anchored)
        assertNotNull(res.hit)
        assertEquals("春秋", res.hit!!.era)
        assertTrue(res.othersCount >= 1)
        // 现代晋城作为今址参考层候选保留在列表，不丢层
        assertNotNull(res.candidates.firstOrNull { it.id == "P057" })
    }

    @Test
    fun `unknown name yields no candidate reason`() {
        val res = ChronoPlaces.resolve("不存在的地名甲")
        assertEquals(ChronoPlaces.PlaceMissReason.NO_CANDIDATE, res.reason)
        assertNull(res.hit)
    }

    @Test
    fun `anchored but all out of span yields anchored none hit`() {
        val res = ChronoPlaces.resolve("晋城", year = -722)
        assertEquals(ChronoPlaces.PlaceMissReason.ANCHORED_NONE_HIT, res.reason)
        assertNull(res.hit)
    }

    @Test
    fun `tier1 site plots point tier3 text plots block only`() {
        val qufu = PlaceGeo.of("P001")
        assertNotNull(qufu)
        assertTrue(qufu!!.canPlotPoint)

        val changshao = PlaceGeo.of("P050")
        assertNotNull(changshao)
        assertFalse(changshao!!.canPlotPoint)
        assertTrue(changshao!!.isBlock)
    }

    @Test
    fun `tier2 atlas point carries nonblank citation`() {
        val jiang = PlaceGeo.of("P003")
        assertNotNull(jiang)
        assertTrue(jiang!!.canPlotPoint)
        assertTrue(jiang.source.label.isNotBlank())
    }
}
