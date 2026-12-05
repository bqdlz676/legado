package io.legado.app.ui.map.view

import io.legado.app.ui.map.host.GpuForegroundGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-503 [GpuGateVisualPlan] 单测：持有者 / 降级静态帧指示，release 幂等口径。
 */
class GpuGateViewTest {

    @Test
    fun `空闲指示 holder 为 null 且未持有`() {
        val indicator = GpuGateVisualPlan.indicator(null, emptySet())
        assertNull(indicator.holder)
        assertFalse(indicator.held)
    }

    @Test
    fun `空闲标签为 GPU 空闲`() {
        assertEquals("GPU 空闲", GpuGateVisualPlan.holderText(null))
    }

    @Test
    fun `持有态 holder 透传`() {
        val indicator = GpuGateVisualPlan.indicator("map-shell:Globe3D", emptySet())
        assertEquals("map-shell:Globe3D", indicator.holder)
    }

    @Test
    fun `持有态 held 为 true`() {
        assertTrue(GpuGateVisualPlan.indicator("reader-page", emptySet()).held)
    }

    @Test
    fun `降级集合为空时无静态帧行`() {
        assertTrue(GpuGateVisualPlan.degradedRows(emptySet()).isEmpty())
    }

    @Test
    fun `降级行列出来被抢占 owner`() {
        val rows = GpuGateVisualPlan.degradedRows(setOf("reader-page"))
        assertEquals(listOf("reader-page"), rows.map { it.owner })
    }

    @Test
    fun `持有者标签透传 owner 原文`() {
        assertEquals("map-shell:Sky", GpuGateVisualPlan.holderText("map-shell:Sky"))
    }

    @Test
    fun `release 当前持有者返回 RELEASED`() {
        val gate = GpuForegroundGate()
        gate.acquire("map-page")
        assertEquals(GpuGateVisualPlan.ReleaseOutcome.RELEASED, GpuGateVisualPlan.releaseSafe(gate, "map-page"))
    }

    @Test
    fun `二次 release 同一 owner 返回 NOOP 幂等`() {
        val gate = GpuForegroundGate()
        gate.acquire("map-page")
        GpuGateVisualPlan.releaseSafe(gate, "map-page")
        assertEquals(GpuGateVisualPlan.ReleaseOutcome.NOOP, GpuGateVisualPlan.releaseSafe(gate, "map-page"))
    }

    @Test
    fun `release 非持有者返回 NOOP`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        assertEquals(GpuGateVisualPlan.ReleaseOutcome.NOOP, GpuGateVisualPlan.releaseSafe(gate, "map-page"))
    }

    @Test
    fun `空门 release 返回 NOOP 不抛异常`() {
        val gate = GpuForegroundGate()
        assertEquals(GpuGateVisualPlan.ReleaseOutcome.NOOP, GpuGateVisualPlan.releaseSafe(gate, "reader-page"))
        assertFalse(gate.isHeld())
    }

    @Test
    fun `降级方不被误判为当前持有者`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.acquire("map-page", preempt = true)
        val indicator = GpuGateVisualPlan.indicator(gate.currentHolder(), gate.degradedOwners())
        assertEquals("map-page", indicator.holder)
        assertFalse(indicator.degraded.contains("map-page"))
        assertTrue(indicator.degraded.contains("reader-page"))
    }

    @Test
    fun `降级行文案前缀为静态帧`() {
        val row = GpuGateVisualPlan.degradedRows(setOf("reader-page")).first()
        assertTrue(row.label.startsWith("静态帧"))
    }

    @Test
    fun `多降级方全部成行`() {
        val rows = GpuGateVisualPlan.degradedRows(setOf("reader-page", "map-shell:Planar2D"))
        assertEquals(2, rows.size)
        assertEquals(setOf("reader-page", "map-shell:Planar2D"), rows.map { it.owner }.toSet())
    }

    @Test
    fun `指示模型降级集合为快照副本 不回写内部集合`() {
        val indicator = GpuGateVisualPlan.indicator("map-page", setOf("reader-page"))
        val snapshot = indicator.degraded
        assertEquals(setOf("reader-page"), snapshot)
    }
}
