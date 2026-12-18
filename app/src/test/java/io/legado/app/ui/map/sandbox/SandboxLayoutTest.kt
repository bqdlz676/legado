package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 布点与标签密度的纯 JVM 单测。
 *
 * 判据来源：`docs/规格-名著沙盘空间-v2.md` §五（性能卡口与标签密度）与
 * `SandboxLayout` / `SandboxLabelDensity` 类注释里写死的三条、三条不变式。
 */
class SandboxLayoutTest {

    private fun node(id: String, x: Double, y: Double, role: String = "other", p: Int = 0) =
        LayoutNode(id, x, y, role, p)

    private fun layout(
        nodes: List<LayoutNode>,
        w: Float = 800f,
        h: Float = 600f,
        max: Int = 0,
    ) = SandboxLayout.layout(w, h, 0.0, 100.0, 0.0, 100.0, nodes, max)

    // ── 布点：退化输入 ──

    @Test
    fun `空输入给出空结果`() {
        val r = layout(emptyList())
        assertTrue(r.placed.isEmpty())
        assertTrue(r.hiddenIds.isEmpty())
    }

    @Test
    fun `画布宽为零全部转 hidden`() {
        val r = SandboxLayout.layout(0f, 600f, 0.0, 100.0, 0.0, 100.0, listOf(node("a", 50.0, 50.0)))
        assertTrue(r.placed.isEmpty())
        assertEquals(listOf("a"), r.hiddenIds)
    }

    @Test
    fun `世界边界退化全部转 hidden`() {
        val r = SandboxLayout.layout(800f, 600f, 10.0, 10.0, 0.0, 100.0, listOf(node("a", 50.0, 50.0)))
        assertTrue(r.placed.isEmpty())
        assertEquals(listOf("a"), r.hiddenIds)
    }

    @Test
    fun `NaN 坐标被过滤`() {
        val r = layout(listOf(node("bad", Double.NaN, 50.0), node("ok", 50.0, 50.0)))
        assertEquals(1, r.placed.size)
        assertEquals("ok", r.placed[0].id)
    }

    // ── 布点：坐标映射与边界 ──

    @Test
    fun `单点居中落在画布中心`() {
        val r = layout(listOf(node("c", 50.0, 50.0)))
        assertEquals(1, r.placed.size)
        assertEquals(400f, r.placed[0].cx, 0.5f)
        assertEquals(300f, r.placed[0].cy, 0.5f)
    }

    @Test
    fun `角落出界点被 clamp 到内边距`() {
        val r = layout(listOf(node("corner", -20.0, -20.0)))
        assertEquals(SandboxLayout.CANVAS_PAD, r.placed[0].cx, 0.01f)
        assertEquals(SandboxLayout.CANVAS_PAD, r.placed[0].cy, 0.01f)
    }

    @Test
    fun `标签落在画布内`() {
        val r = layout(listOf(node("e", 0.0, 0.0), node("f", 100.0, 100.0)))
        for (p in r.placed) {
            assertTrue(p.labelX >= 0f && p.labelX <= 800f)
            assertTrue(p.labelY >= 0f && p.labelY <= 600f)
        }
    }

    // ── 布点：重叠消解 ──

    @Test
    fun `同点位的第二个标签被挪开`() {
        val r = layout(listOf(node("a", 50.0, 50.0), node("b", 50.0, 50.0)))
        assertEquals(2, r.placed.size)
        val a = r.placed.first { it.id == "a" }
        val b = r.placed.first { it.id == "b" }
        assertTrue(a.labelY != b.labelY)
    }

    @Test
    fun `重叠时不会把第二个直接隐藏`() {
        val r = layout(listOf(node("a", 50.0, 50.0), node("b", 50.0, 50.0)))
        assertFalse(r.placed.any { it.hidden })
    }

    // ── 布点：密度上限与优先级 ──

    @Test
    fun `超过同屏上限按优先级截断`() {
        val nodes = (0 until 10).map { node("n$it", 40.0 + it, 50.0, "other") }
        val r = layout(nodes, max = 4)
        assertEquals(4, r.placed.size)
        assertEquals(6, r.hiddenIds.size)
    }

    @Test
    fun `主角优先于配角被保留`() {
        val nodes = listOf(
            node("o1", 50.0, 50.0, "other"),
            node("s1", 51.0, 50.0, "supporting"),
            node("p1", 52.0, 50.0, "protagonist"),
        )
        val r = layout(nodes, max = 1)
        assertEquals("p1", r.placed[0].id)
    }

    @Test
    fun `同输入两次布点结果一致`() {
        val nodes = (0 until 20).map { node("n$it", 10.0 + it * 4, 20.0 + it * 3, "supporting") }
        val r1 = layout(nodes, max = 8)
        val r2 = layout(nodes.reversed(), max = 8)
        assertEquals(r1.placed.map { it.id }, r2.placed.map { it.id })
    }

    @Test
    fun `两点距离按屏幕坐标算`() {
        val r = layout(listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)))
        val a = r.placed.first { it.id == "a" }
        val b = r.placed.first { it.id == "b" }
        assertTrue(SandboxLayout.distance(a, b) > 0f)
    }

    // ── 标签密度 ──

    private fun cand(id: String, role: String, d: Float, sel: Boolean = false) =
        LabelCandidate(id, role, d, sel)

    @Test
    fun `满档全部保留`() {
        val list = listOf(cand("p", "protagonist", 1f), cand("s", "supporting", 2f), cand("o", "other", 3f))
        assertEquals(3, SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.FULL, 0).size)
    }

    @Test
    fun `第二档隐藏 other`() {
        val list = listOf(cand("p", "protagonist", 1f), cand("s", "supporting", 2f), cand("o", "other", 3f))
        val ids = SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.NO_OTHER, 0)
        assertEquals(listOf("p", "s"), ids)
    }

    @Test
    fun `第三档只留主角与选中`() {
        val list = listOf(cand("p", "protagonist", 1f), cand("s", "supporting", 2f), cand("o", "other", 3f))
        val ids = SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.NO_SUPPORTING, 0)
        assertEquals(listOf("p"), ids)
    }

    @Test
    fun `第三档选中项仍保留`() {
        val list = listOf(cand("p", "protagonist", 1f), cand("s", "supporting", 2f, sel = true))
        val ids = SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.NO_SUPPORTING, 0)
        assertTrue(ids.contains("s"))
    }

    @Test
    fun `预算截断后选中项补回`() {
        val list = listOf(
            cand("p1", "protagonist", 1f),
            cand("p2", "protagonist", 2f),
            cand("far", "supporting", 99f, sel = true),
        )
        val ids = SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.FULL, 2)
        assertTrue(ids.contains("far"))
    }

    @Test
    fun `预算为零视为不限`() {
        val list = (0 until 20).map { cand("n$it", "supporting", it.toFloat()) }
        assertEquals(20, SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.FULL, 0).size)
    }

    @Test
    fun `空输入返回空`() {
        assertTrue(SandboxLabelDensity.pick(emptyList(), SandboxLabelDensity.Density.FULL, 5).isEmpty())
    }

    @Test
    fun `输出顺序与输入顺序无关`() {
        val a = listOf(cand("x", "supporting", 3f), cand("y", "supporting", 1f), cand("z", "supporting", 2f))
        val r1 = SandboxLabelDensity.pick(a, SandboxLabelDensity.Density.FULL, 0)
        val r2 = SandboxLabelDensity.pick(a.reversed(), SandboxLabelDensity.Density.FULL, 0)
        assertEquals(r1, r2)
    }

    @Test
    fun `visibleAt 三档判定`() {
        assertTrue(SandboxLabelDensity.visibleAt(SandboxLabelDensity.Density.FULL, "other", false))
        assertFalse(SandboxLabelDensity.visibleAt(SandboxLabelDensity.Density.NO_OTHER, "other", false))
        assertTrue(SandboxLabelDensity.visibleAt(SandboxLabelDensity.Density.NO_OTHER, "other", true))
        assertFalse(
            SandboxLabelDensity.visibleAt(SandboxLabelDensity.Density.NO_SUPPORTING, "supporting", false),
        )
        assertTrue(
            SandboxLabelDensity.visibleAt(SandboxLabelDensity.Density.NO_SUPPORTING, "protagonist", false),
        )
    }

    @Test
    fun `近距离在截断时优先`() {
        val list = listOf(cand("far", "supporting", 90f), cand("near", "supporting", 1f))
        assertEquals(listOf("near"), SandboxLabelDensity.pick(list, SandboxLabelDensity.Density.FULL, 1))
    }
}
