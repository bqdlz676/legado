package io.legado.app.core.text.layout.tatter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 安全内框单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧内框避开孔洞与缺口；⑨内框不足判 collapsed 并 relaxed 回退；
 * ⑩relaxed 仍不足返整页标 degenerate。夹具默认页 300×480，最小可排 120×160。
 */
class SafeBoxTest {

    private fun spec(depth: Double = 0.0) =
        WearSpec.of(holeCount = 0, holeRadiusPx = 0.0, tearDepthPx = depth, cornerCutPx = 0.0, 300.0, 480.0)

    private fun hole(cx: Double, cy: Double, r: Double) = Hole(cx, cy, r)

    // ⑧ 孔洞外接正方形与内框不相交；撕裂缺口的法向侵入被内框上沿让出。
    @Test
    fun `safe box avoids holes and teardrops`() {
        val hole = hole(20.0, 20.0, 15.0)
        val aroundHole = SafeBox.safe(300.0, 480.0, listOf(hole), emptyList())
        assertFalse(aroundHole.box.degenerate)
        val intersects = hole.cx - hole.radiusPx < aroundHole.box.right &&
            hole.cx + hole.radiusPx > aroundHole.box.left &&
            hole.cy - hole.radiusPx < aroundHole.box.bottom &&
            hole.cy + hole.radiusPx > aroundHole.box.top
        assertFalse(intersects)

        val tear = TearEdge.edge(spec(depth = 30.0), TearSide.TOP, 300.0, samples = 5, seed = 5L)
        val expectedTop = tear.points.maxOf { it.y }.coerceAtLeast(0.0)
        val aroundTear = SafeBox.safe(300.0, 480.0, emptyList(), listOf(tear))
        assertTrue(aroundTear.box.top >= expectedTop - 1e-9)
    }

    // ⑨ 主框避让孔洞后宽不足：判 collapsed，回退仅避缺口的 relaxed 内框（整页）。
    @Test
    fun `primary insufficient collapses to relaxed frame`() {
        val holes = listOf(
            hole(60.0, 240.0, 30.0),
            hole(150.0, 240.0, 30.0),
            hole(240.0, 240.0, 30.0),
        )
        val box = SafeBox.safe(300.0, 480.0, holes, emptyList())

        assertTrue(box.collapsed)
        assertTrue(box.relaxed)
        assertFalse(box.degenerate)
        assertEquals(300.0, box.box.widthPx, 1e-9)
        assertEquals(480.0, box.box.heightPx, 1e-9)
    }

    // ⑩ relaxed 内框仍不足：返整页标 degenerate；整页宽高与页尺寸一致。
    @Test
    fun `relaxed still insufficient returns whole page degenerate`() {
        val box = SafeBox.safe(100.0, 120.0, listOf(hole(50.0, 60.0, 10.0)), emptyList())

        assertTrue(box.collapsed)
        assertTrue(box.relaxed)
        assertTrue(box.degenerate)
        assertEquals(0.0, box.box.left, 1e-9)
        assertEquals(0.0, box.box.top, 1e-9)
        assertEquals(100.0, box.box.right, 1e-9)
        assertEquals(120.0, box.box.bottom, 1e-9)
    }
}
