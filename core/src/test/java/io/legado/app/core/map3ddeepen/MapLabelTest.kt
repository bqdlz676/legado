package io.legado.app.core.map3ddeepen

import io.legado.app.core.map3ddeepen.label.LabelAvoider
import io.legado.app.core.map3ddeepen.label.LabelHideReason
import io.legado.app.core.map3ddeepen.label.LabelSlot
import io.legado.app.core.map3ddeepen.label.MapLabelCandidate
import io.legado.app.core.map3ddeepen.label.MapLabelOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * map3ddeepen/label 纯计算单测（纯 JVM，只用 org.junit）。
 * 覆盖：重要性优先占位、并列按输入序、重叠下移、越底回卷顶部、回卷后仍冲突降级隐藏、
 * 锚点越界隐藏、跨 kind 允许叠放、计数归集、贴边不相交、空布局基线、负时间戳 / 空白
 * 标识 / 非有限锚点兜底。
 */
class MapLabelTest {

    private fun label(
        id: String,
        kind: String,
        importance: Int,
        x: Double,
        y: Double,
        width: Double = 30.0,
        height: Double = 10.0,
    ) = MapLabelCandidate(id, kind, importance, x, y, width, height)

    @Test
    fun `higher importance occupies the anchor row first`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("b", "city", 5, 5.0, 5.0),
                label("a", "city", 10, 5.0, 5.0),
            ),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(2, layout.placedCount)
        assertEquals(0, layout.hiddenCount)
        assertEquals("a", layout.placed[0].candidate.id)
        assertEquals(5.0, layout.placed[0].slot.y, 1e-9)
        assertEquals(17.0, layout.placed[1].slot.y, 1e-9)
    }

    @Test
    fun `tied importance keeps input order`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("first", "city", 5, 5.0, 5.0),
                label("second", "city", 5, 5.0, 5.0),
            ),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals("first", layout.placed[0].candidate.id)
        assertEquals("second", layout.placed[1].candidate.id)
        assertEquals(17.0, layout.placed[1].slot.y, 1e-9)
    }

    @Test
    fun `overlapping label shifts down by one row`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("a", "city", 10, 5.0, 5.0),
                label("b", "city", 5, 5.0, 5.0),
            ),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        val shifted = layout.placed.first { it.candidate.id == "b" }
        assertEquals(17.0, shifted.slot.y, 1e-9)
        assertEquals(2, shifted.attempts)
    }

    @Test
    fun `overflowing bottom wraps back to top`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("a", "city", 10, 5.0, 14.0),
                label("b", "city", 5, 5.0, 14.0),
            ),
            viewportW = 100.0,
            viewportH = 24.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(2, layout.placedCount)
        val wrapped = layout.placed.first { it.candidate.id == "b" }
        assertEquals(0.0, wrapped.slot.y, 1e-9)
        // 向下探测未入列即出界返回 null，attempts 只累加回卷段的 1 行。
        assertEquals(1, wrapped.attempts)
    }

    @Test
    fun `no room after wrap drops label with reason`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("a", "city", 10, 5.0, 0.0),
                label("c", "city", 9, 5.0, 12.0),
                label("b", "city", 5, 5.0, 12.0),
            ),
            viewportW = 100.0,
            viewportH = 24.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(2, layout.placedCount)
        assertEquals(1, layout.hiddenCount)
        assertEquals("b", layout.hidden[0].candidate.id)
        assertEquals(LabelHideReason.NO_ROOM_AFTER_WRAP, layout.hidden[0].reason)
    }

    @Test
    fun `anchor outside viewport is hidden`() {
        val right = LabelAvoider.arrange(
            listOf(label("r", "city", 5, 90.0, 5.0, width = 30.0, height = 10.0)),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(1, right.hiddenCount)
        assertEquals(LabelHideReason.ANCHOR_OUTSIDE_VIEWPORT, right.hidden[0].reason)

        val bottom = LabelAvoider.arrange(
            listOf(label("bot", "city", 5, 5.0, 55.0, height = 10.0)),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(LabelHideReason.ANCHOR_OUTSIDE_VIEWPORT, bottom.hidden[0].reason)
    }

    @Test
    fun `different kinds may overlap`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("a", "city", 10, 5.0, 5.0),
                label("r", "river", 10, 5.0, 5.0),
            ),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(2, layout.placedCount)
        assertTrue(layout.placed.all { it.slot.y == 5.0 })
    }

    @Test
    fun `placed and hidden counts align`() {
        val layout = LabelAvoider.arrange(
            listOf(
                label("a", "city", 10, 5.0, 5.0),
                label("b", "city", 5, 5.0, 5.0),
                label("out", "city", 5, 120.0, 5.0),
            ),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(2, layout.placedCount)
        assertEquals(1, layout.hiddenCount)
        assertEquals(3, layout.total)
    }

    @Test
    fun `edge touching is not an overlap`() {
        val a = LabelSlot("a", "city", 0.0, 0.0, 30.0, 10.0)
        val adjacent = LabelSlot("b", "city", 30.0, 0.0, 30.0, 10.0)
        val crossing = LabelSlot("c", "city", 29.0, 0.0, 30.0, 10.0)
        assertFalse(a.overlaps(adjacent))
        assertTrue(a.overlaps(crossing))
    }

    @Test
    fun `empty input yields empty layout`() {
        val layout = LabelAvoider.arrange(
            emptyList(),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 9L,
        )
        assertEquals(0, layout.placedCount)
        assertEquals(0, layout.hiddenCount)
        assertEquals(0, layout.total)
        assertTrue(layout.slots.isEmpty())
        assertEquals(9L, layout.recordedAtMs)
    }

    @Test
    fun `negative timestamp is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LabelAvoider.arrange(emptyList(), 100.0, 60.0, 2.0, nowMs = -1L)
        }
    }

    @Test
    fun `blank id and kind are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            label("  ", "city", 5, 5.0, 5.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            label("x", " ", 5, 5.0, 5.0)
        }
    }

    @Test
    fun `non finite anchor is hidden as outside`() {
        val layout = LabelAvoider.arrange(
            listOf(label("nan", "city", 5, Double.NaN, 5.0)),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(1, layout.hiddenCount)
        assertEquals(LabelHideReason.ANCHOR_OUTSIDE_VIEWPORT, layout.hidden[0].reason)
    }

    @Test
    fun `placed first row reports one attempt`() {
        val layout = LabelAvoider.arrange(
            listOf(label("a", "city", 10, 5.0, 5.0)),
            viewportW = 100.0,
            viewportH = 60.0,
            gap = 2.0,
            nowMs = 1L,
        )
        assertEquals(1, layout.placed[0].attempts)
    }
}
