package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双层地形叠加单测。
 *
 * 重点在两类边界：
 * 1. 补丁缺席时，叠加层必须与 base 完全等价（否则「没补丁」也会改变地形，违反最小惊讶）；
 * 2. 补丁边界处权重连续降到 0（否则出现直角台阶）。
 */
class SandboxCompositeTerrainTest {

    private fun const(v: Double) = object : TerrainElevation {
        override fun heightAt(lat: Double, lng: Double) = v
    }

    private val box = CompositeTerrainElevation.PatchBounds(0.2, 0.8, 0.2, 0.8)

    @Test
    fun `无补丁时等价于 base`() {
        val c = CompositeTerrainElevation(base = const(3.0))
        assertEquals(3.0, c.heightAt(0.5, 0.5), 1e-9)
    }

    @Test
    fun `无边界时补丁全权重叠加`() {
        val c = CompositeTerrainElevation(base = const(1.0), patch = const(2.0))
        assertEquals(3.0, c.heightAt(0.5, 0.5), 1e-9)
    }

    @Test
    fun `中心点全权重`() {
        val c = CompositeTerrainElevation(base = const(0.0), patch = const(4.0), bounds = box)
        assertEquals(4.0, c.heightAt(0.5, 0.5), 1e-9)
    }

    @Test
    fun `边界上权重为零`() {
        val c = CompositeTerrainElevation(base = const(1.0), patch = const(4.0), bounds = box)
        assertEquals(1.0, c.heightAt(0.2, 0.5), 1e-9)
    }

    @Test
    fun `出界权重为零`() {
        val c = CompositeTerrainElevation(base = const(1.0), patch = const(4.0), bounds = box)
        assertEquals(1.0, c.heightAt(0.0, 0.5), 1e-9)
        assertEquals(1.0, c.heightAt(0.9, 0.9), 1e-9)
    }

    @Test
    fun `羽化区内权重线性过渡`() {
        val c = CompositeTerrainElevation(
            base = const(0.0), patch = const(10.0), bounds = box, feather = 0.1,
        )
        // 距左边界 0.05，羽化宽 0.1 → 权重 0.5
        assertEquals(5.0, c.heightAt(0.25, 0.5), 1e-9)
    }

    @Test
    fun `羽化宽度为零时向内即满权重`() {
        val c = CompositeTerrainElevation(
            base = const(0.0), patch = const(10.0), bounds = box, feather = 0.0,
        )
        assertEquals(10.0, c.heightAt(0.21, 0.5), 1e-9)
    }

    @Test
    fun `补丁为 NaN 视为缺席`() {
        val c = CompositeTerrainElevation(base = const(2.0), patch = const(Double.NaN))
        assertEquals(2.0, c.heightAt(0.5, 0.5), 1e-9)
    }

    @Test
    fun `补丁抛异常视为缺席`() {
        val boom = object : TerrainElevation {
            override fun heightAt(lat: Double, lng: Double): Double = throw IllegalStateException("x")
        }
        val c = CompositeTerrainElevation(base = const(2.0), patch = boom)
        assertEquals(2.0, c.heightAt(0.5, 0.5), 1e-9)
    }

    @Test
    fun `结果恒为有限值`() {
        val c = CompositeTerrainElevation(
            base = const(Double.POSITIVE_INFINITY), patch = const(1.0), bounds = box,
        )
        assertTrue(c.heightAt(0.5, 0.5).isFinite())
    }

    @Test
    fun `权重恒在 0 到 1`() {
        val c = CompositeTerrainElevation(bounds = box, feather = 0.3)
        var lat = -1.0
        while (lat <= 2.0) {
            var lng = -1.0
            while (lng <= 2.0) {
                val w = c.weightAt(lat, lng)
                assertTrue("w=$w at ($lat,$lng)", w >= 0.0 && w <= 1.0)
                lng += 0.17
            }
            lat += 0.17
        }
    }

    @Test
    fun `同输入两次结果一致`() {
        val c = CompositeTerrainElevation(base = const(1.5), patch = const(2.5), bounds = box)
        assertEquals(c.heightAt(0.43, 0.61), c.heightAt(0.43, 0.61), 0.0)
    }
}
