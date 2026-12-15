package io.legado.app.contrast

import io.legado.app.contrast.ui.VerticalGrid
import io.legado.app.contrast.ui.VerticalTextPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerticalTextLayoutTest {

    @Test
    fun grid_metrics_follow_gl033_ratios() {
        val g = VerticalGrid.of(width = 360f, height = 600f, charSize = 18f, margin = 20f)
        assertEquals(45f, g.colPitch, 1e-3f) // 2.5 × 18
        assertEquals(32.4f, g.rowPitch, 1e-3f) // 1.8 × 18
        assertEquals(7, g.cols) // floor(320 / 45)
        assertEquals(17, g.rows) // floor(560 / 32.4)
        assertEquals(119, g.capacity)
    }

    @Test
    fun layout_fills_columns_right_to_left() {
        val g = VerticalGrid.of(360f, 600f, 18f, 20f)
        val text = "甲乙丙丁戊己庚辛壬癸子丑寅卯辰巳午未申酉"
        val cells = g.layout(text)
        assertEquals(20, cells.size)
        assertEquals(0, cells[0].col)
        assertEquals(0, cells[0].row)
        assertEquals("未", cells[17].ch)
        assertEquals(1, cells[17].col)
        assertEquals(0, cells[17].row)
        assertEquals("申", cells[18].ch)
        assertEquals(1, cells[18].col)
        assertEquals(1, cells[18].row)
    }

    @Test
    fun hit_test_maps_tap_back_to_the_character() {
        val g = VerticalGrid.of(360f, 600f, 18f, 20f)
        val cells = g.layout("甲乙丙丁戊己庚辛壬癸子丑寅卯辰巳午未申酉")
        val x = g.cellLeft(1) + 9f
        val y = g.baselineY(1) - 9f
        val hit = g.hitTest(cells, x, y)
        assertEquals("申", hit?.ch)

        // 网格外/空位不误命中
        assertNull(g.hitTest(cells, 1f, 1f))
        assertNull(g.hitTest(cells, g.cellLeft(6) + 9f, g.baselineY(16) - 9f))
    }

    @Test
    fun paginate_splits_by_capacity() {
        assertEquals(listOf("甲乙", "丙丁", "戊"), VerticalTextPages.paginate("甲乙丙丁戊", 2))
        assertEquals(emptyList<String>(), VerticalTextPages.paginate("", 10))
    }

    @Test
    fun normalize_drops_newlines_and_full_width_spaces() {
        assertEquals("abcd", VerticalTextPages.normalize("a\nb c\u3000d"))
    }

    @Test
    fun term_covering_prefers_longest_term_and_falls_back_to_single_char() {
        val flat = "鲁隐公元年郑伯克段于鄢晋侯"
        val terms = listOf("鲁隐公元年", "郑伯克段于鄢", "晋")
        assertEquals("鲁隐公元年", VerticalTextPages.termCovering(flat, 2, terms))
        assertEquals("郑伯克段于鄢", VerticalTextPages.termCovering(flat, 6, terms))
        // 「鲁隐公元年郑伯克段于鄢晋侯」下标：0-4 鲁隐公元年 / 5-10 郑伯克段于鄢 / 11 晋 / 12 侯
        assertEquals("晋", VerticalTextPages.termCovering(flat, 11, terms))
        assertNull(VerticalTextPages.termCovering(flat, 12, terms))
        assertNull(VerticalTextPages.termCovering("ABC", 1, terms))
        assertNull(VerticalTextPages.termCovering(flat, 999, terms))
    }
}