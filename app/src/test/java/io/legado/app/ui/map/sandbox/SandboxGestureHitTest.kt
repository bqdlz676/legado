package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势仲裁与点击命中单测。
 *
 * 这两类东西过去只能靠真机连测，而真机在这一轮里拿不到。
 * 把判定抽成纯函数之后，「手势会不会冲突」「重叠点选谁」都变成可穷举的判定，
 * 于是规格 §九 第 16 条从人眼项变成机器项。
 */
class SandboxGestureHitTest {

    // ── 手势仲裁 ──

    @Test
    fun `短点出气泡`() {
        assertEquals(SandboxGesture.Tap, SandboxGestureArbiter.resolve(SandboxGestureArbiter.Fact(120L)))
    }

    @Test
    fun `长按出放大镜`() {
        assertEquals(
            SandboxGesture.LongPress,
            SandboxGestureArbiter.resolve(SandboxGestureArbiter.Fact(400L)),
        )
    }

    @Test
    fun `死区判成短点`() {
        assertEquals(
            SandboxGesture.Tap,
            SandboxGestureArbiter.resolve(SandboxGestureArbiter.Fact(350L)),
        )
    }

    @Test
    fun `死区边界左闭右开`() {
        assertTrue(SandboxGestureArbiter.inDeadZone(300L))
        assertTrue(SandboxGestureArbiter.inDeadZone(399L))
        assertFalse(SandboxGestureArbiter.inDeadZone(400L))
        assertFalse(SandboxGestureArbiter.inDeadZone(299L))
    }

    @Test
    fun `拖动优先于时长`() {
        // 先长按再拖动，应当平移画布而不是出放大镜
        assertEquals(
            SandboxGesture.Drag,
            SandboxGestureArbiter.resolve(SandboxGestureArbiter.Fact(900L, dx = 40f, dy = 0f)),
        )
    }

    @Test
    fun `键位区屏蔽一切手势`() {
        assertEquals(
            SandboxGesture.Blocked,
            SandboxGestureArbiter.resolve(
                SandboxGestureArbiter.Fact(100L, dx = 50f, dy = 50f, startInKeyRect = true),
            ),
        )
    }

    @Test
    fun `容差内位移不算拖动`() {
        assertEquals(
            SandboxGesture.Tap,
            SandboxGestureArbiter.resolve(SandboxGestureArbiter.Fact(150L, dx = 3f, dy = 4f)),
        )
    }

    @Test
    fun `容差边界外算拖动`() {
        assertTrue(SandboxGestureArbiter.moved(SandboxGestureArbiter.Fact(0L, dx = 6f, dy = 6f)))
    }

    @Test
    fun `NaN 位移不算拖动`() {
        assertFalse(SandboxGestureArbiter.moved(SandboxGestureArbiter.Fact(0L, dx = Float.NaN, dy = 1f)))
    }

    @Test
    fun `四种结论互斥且覆盖`() {
        val seen = HashSet<SandboxGesture>()
        val durations = longArrayOf(0L, 299L, 300L, 399L, 400L, 5000L)
        for (d in durations) {
            for (key in booleanArrayOf(false, true)) {
                for (dx in floatArrayOf(0f, 100f)) {
                    seen.add(
                        SandboxGestureArbiter.resolve(
                            SandboxGestureArbiter.Fact(d, dx = dx, startInKeyRect = key),
                        ),
                    )
                }
            }
        }
        assertEquals(4, seen.size)
    }

    // ── 命中判定 ──

    private fun node(id: String, cx: Float, cy: Float, hidden: Boolean = false) = PlacedNode(
        id = id, cx = cx, cy = cy,
        labelX = cx, labelY = cy - 10f, labelAbove = true, hidden = hidden,
    )

    @Test
    fun `空列表不命中`() {
        assertNull(SandboxHitTest.hit(emptyList(), 0f, 0f))
    }

    @Test
    fun `正中心命中`() {
        assertEquals("a", SandboxHitTest.hit(listOf(node("a", 100f, 100f)), 100f, 100f))
    }

    @Test
    fun `半径外不命中`() {
        assertNull(SandboxHitTest.hit(listOf(node("a", 100f, 100f)), 200f, 200f))
    }

    @Test
    fun `半径边界内命中`() {
        assertEquals("a", SandboxHitTest.hit(listOf(node("a", 100f, 100f)), 117f, 100f))
    }

    @Test
    fun `两点重叠时取更近者`() {
        val nodes = listOf(node("far", 100f, 100f), node("near", 106f, 100f))
        assertEquals("near", SandboxHitTest.hit(nodes, 107f, 100f))
    }

    @Test
    fun `等距时按 id 字典序`() {
        val nodes = listOf(node("b", 94f, 100f), node("a", 106f, 100f))
        assertEquals("a", SandboxHitTest.hit(nodes, 100f, 100f))
    }

    @Test
    fun `标签隐藏的节点不参与标签命中`() {
        val nodes = listOf(node("a", 100f, 100f, hidden = true))
        assertNull(SandboxHitTest.hitLabel(nodes, 100f, 95f))
    }

    @Test
    fun `标签矩形命中`() {
        val nodes = listOf(node("a", 100f, 100f))
        // 标签底边中心在 (100, 90)，矩形为 x∈[68,132]、y∈[72,90]
        assertEquals("a", SandboxHitTest.hitLabel(nodes, 100f, 85f))
    }

    @Test
    fun `标签矩形外不命中`() {
        val nodes = listOf(node("a", 100f, 100f))
        assertNull(SandboxHitTest.hitLabel(nodes, 100f, 91f))
    }

    @Test
    fun `非法触点不命中`() {
        val nodes = listOf(node("a", 100f, 100f))
        assertNull(SandboxHitTest.hit(nodes, Float.NaN, 100f))
    }

    @Test
    fun `半径非法不命中`() {
        val nodes = listOf(node("a", 100f, 100f))
        assertNull(SandboxHitTest.hit(nodes, 100f, 100f, radius = -1f))
    }

    @Test
    fun `距离函数与几何一致`() {
        val n = node("a", 100f, 100f)
        assertEquals(5f, SandboxHitTest.distanceTo(n, 103f, 104f), 1e-4f)
    }
}
