package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 沙盘地形网格装配单测（纯 JVM，不引 Android / Compose）。
 *
 * 判据：三角索引口径（每 3 个一三角）、法线朝上、全平高程标记 flat、违约采样器
 * （抛异常 / NaN）钳零兜底不崩。网格投影 / 上色归 Compose pass，不在本件覆盖。
 */
class SandboxTerrainMeshTest {

    private val focus = LatLng(35.6, 112.0)
    private val halfSpan = SandboxConfig.TERRAIN_MESH_HALF_SPAN_DEG

    @Test
    fun `低配网格三角数与索引口径`() {
        val mesh = SandboxTerrainMeshBuilder.build(
            elevation = TerrainElevation.Flat,
            focus = focus,
            halfSpanDeg = halfSpan,
            tier = SandboxMeshTier.LOW,
        )
        val steps = SandboxConfig.TERRAIN_MESH_STEPS_LOW
        val expectedTris = 2 * (steps - 1) * (steps - 1)
        assertEquals(steps, mesh.cols)
        assertEquals(steps, mesh.rows)
        assertEquals(expectedTris, mesh.triangles)
        assertEquals(expectedTris * 3, mesh.indices.size)
        // 索引全部落在顶点区间内，不越界。
        mesh.indices.forEach { index ->
            assertTrue(index >= 0 && index < mesh.vertices.size)
        }
    }

    @Test
    fun `所有顶点法线朝上不指向地下`() {
        val ridge = TerrainElevation { lat, lng ->
            val u = (lng - 106.0) / 12.0
            val v = (lat - 29.6) / 12.0
            (1.0 - abs(u - v) * 2.0).coerceAtLeast(0.0) * 12.0
        }
        val mesh = SandboxTerrainMeshBuilder.build(
            elevation = ridge,
            focus = focus,
            halfSpanDeg = halfSpan,
            tier = SandboxMeshTier.MID,
        )
        mesh.vertices.forEach { v ->
            assertTrue(v.normal.z >= 0.0)
            assertTrue(v.normal.length() in 0.999..1.001)
        }
    }

    @Test
    fun `全平高程标记 flat 且不造隆起`() {
        val mesh = SandboxTerrainMeshBuilder.build(
            elevation = TerrainElevation.Flat,
            focus = focus,
            halfSpanDeg = halfSpan,
            tier = SandboxMeshTier.MID,
        )
        assertTrue(mesh.flat)
        mesh.vertices.forEach { v -> assertEquals(0.0, v.up, 1e-9) }
    }

    @Test
    fun `违约采样器抛异常或 NaN 钳零不崩`() {
        val bad = TerrainElevation { lat, lng ->
            if (lat > 35.6) throw IllegalStateException("boom")
            if (lng > 112.0) Double.NaN
            8.0
        }
        val mesh = SandboxTerrainMeshBuilder.build(
            elevation = bad,
            focus = focus,
            halfSpanDeg = halfSpan,
            tier = SandboxMeshTier.LOW,
        )
        // 异常 / NaN 点钳 0；其余点保留高程；不抛穿透。
        assertTrue(mesh.vertices.any { it.up > 0.0 })
        assertTrue(mesh.vertices.all { it.up.isFinite() && it.up >= 0.0 })
    }

    @Test
    fun `档位三角预算上限不被突破`() {
        SandboxMeshTier.values().forEach { tier ->
            val mesh = SandboxTerrainMeshBuilder.build(
                elevation = TerrainElevation.Flat,
                focus = focus,
                halfSpanDeg = halfSpan,
                tier = tier,
            )
            assertTrue(mesh.triangles <= SandboxTerrainMeshBuilder.triangleBudget(tier))
        }
    }
}
