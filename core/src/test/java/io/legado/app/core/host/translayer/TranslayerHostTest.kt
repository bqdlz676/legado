package io.legado.app.core.host.translayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 译文浮层布局单测：逐条对照派单判据，断言均为具体值——改坏行映射与高度口径即变红。
 */
class TranslayerHostTest {

    private fun host() = TranslayerHost()

    private fun layout(
        source: List<String>,
        target: List<String>,
        lineHeight: Int = 20,
        wrapChars: Int = 10,
        gap: Int = 4,
    ) = host().layout(source, target, lineHeight, wrapChars, gap)

    @Test
    fun `equal paragraph counts maps ready and aligned`() {
        val h = host()
        val r = h.layout(listOf("第一段", "第二段"), listOf("译文一", "译文二"), 20, 10, 4)
        assertEquals(LayerMark.OK, r.mark)
        assertEquals(2, r.layout.rowCount)
        assertEquals(0, r.layout.missingCount)
        assertEquals(0, r.layout.extraCount)
        assertEquals(LayerStage.Ready, h.stage())
    }

    @Test
    fun `row mapping keeps source and target indexes in order`() {
        val r = layout(listOf("甲段", "乙段"), listOf("甲译", "乙译"))
        assertEquals(0, r.layout.rows[0].sourceIndex)
        assertEquals(0, r.layout.rows[0].targetIndex)
        assertEquals(1, r.layout.rows[1].sourceIndex)
        assertEquals(1, r.layout.rows[1].targetIndex)
    }

    @Test
    fun `wrapped paragraph yields two source lines`() {
        val r = layout(listOf("一二三四五六七八九十十一"), listOf("译文"))
        assertEquals(2, r.layout.rows[0].sourceLines)
        assertEquals(1, r.layout.rows[0].targetLines)
    }

    @Test
    fun `row height takes larger line count plus gap`() {
        val r = layout(listOf("一二三四五六七八九十十一"), listOf("译文"))
        assertEquals(44, r.layout.rows[0].height)
    }

    @Test
    fun `total height sums every row height`() {
        val r = layout(listOf("第一段内容", "第二段内容"), listOf("译文一", "译文二"))
        assertEquals(48, r.layout.totalHeight)
    }

    @Test
    fun `missing translation paragraph carries marker`() {
        val h = host()
        val r = h.layout(listOf("甲段", "乙段", "丙段"), listOf("甲译", "乙译"), 20, 10, 4)
        assertEquals(1, r.layout.missingCount)
        assertTrue(r.layout.rows[2].missing)
        assertEquals(-1, r.layout.rows[2].targetIndex)
        assertEquals(LayerMark.MISSING, r.mark)
        assertEquals(LayerStage.Degraded, h.stage())
    }

    @Test
    fun `extra translation paragraph records source index minus one`() {
        val r = layout(listOf("甲段", "乙段"), listOf("甲译", "乙译", "丙译"))
        assertEquals(1, r.layout.extraCount)
        assertEquals(-1, r.layout.rows[2].sourceIndex)
        assertEquals(2, r.layout.rows[2].targetIndex)
        assertEquals(LayerMark.EXTRA, r.mark)
    }

    @Test
    fun `blank paragraph occupies one line`() {
        val r = layout(listOf(""), listOf("译文"))
        assertEquals(1, r.layout.rows[0].sourceLines)
    }

    @Test
    fun `wrap chars equal text length stays one line`() {
        val r = layout(listOf("一二三四五六七八九十"), listOf("译文"))
        assertEquals(1, r.layout.rows[0].sourceLines)
    }

    @Test
    fun `eleven chars over ten width wraps to two lines`() {
        val r = layout(listOf("一二三四五六七八九十十一"), listOf("译文"))
        assertEquals(2, r.layout.rows[0].sourceLines)
    }

    @Test
    fun `invalid line height fails and zeroes layout`() {
        val h = host()
        val r = h.layout(listOf("甲段"), listOf("甲译"), 0, 10, 4)
        assertEquals(LayerMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(0, r.layout.totalHeight)
        assertEquals(LayerStage.Failed, h.stage())
    }

    @Test
    fun `invalid wrap chars fails`() {
        val h = host()
        val r = h.layout(listOf("甲段"), listOf("甲译"), 20, 0, 4)
        assertEquals(LayerMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `negative gap fails`() {
        val h = host()
        val r = h.layout(listOf("甲段"), listOf("甲译"), 20, 10, -1)
        assertEquals(LayerMark.INVALID, r.mark)
        assertEquals(LayerStage.Failed, h.stage())
    }

    @Test
    fun `empty source list lands in empty stage`() {
        val h = host()
        val r = h.layout(emptyList(), listOf("甲译"), 20, 10, 4)
        assertEquals(0, r.layout.rowCount)
        assertEquals(LayerStage.Empty, h.stage())
    }

    @Test
    fun `stats record ready missing extra and invalid counts`() {
        val h = host()
        h.layout(listOf("甲段", "乙段"), listOf("甲译", "乙译"), 20, 10, 4)
        h.layout(listOf("甲段", "乙段"), listOf("甲译"), 20, 10, 4)
        h.layout(listOf("甲段"), listOf("甲译"), 0, 10, 4)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(3L, snap["layouts"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["missing"])
        assertEquals(1L, snap["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.layout(listOf("甲段"), listOf("甲译"), 20, 10, 4)
        h.accept(LayerEvent.Reset)
        assertEquals(LayerStage.Empty, h.stage())
        assertEquals(0, h.state().layout.rowCount)
    }
}
