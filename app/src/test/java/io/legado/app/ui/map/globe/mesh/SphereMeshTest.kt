package io.legado.app.ui.map.globe.mesh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 球面网格几何校验（纯 JVM，不依赖 GL）。
 *
 * 守的规格：切片 20——SphereGeometry(100, 128, 128)；赤道到北极连续不中断，
 * 经度 seam 复制一列顶点保证 UV 闭合；法线为单位向量且与位置同向。
 *
 * 历史背景：本类对应 2026-11-23 提交 eeebe1455「拆除旧 GLES 地球仪包」连带删掉的
 * 旧 `ui/globe/SphereMeshTest.kt`。旧 `SphereMesh` 实现在新链路拆为 [SphereGrid]
 * （纯几何数据 + 位移回调），本类按 [SphereGrid] 重建；`render/IcosphereMesh` 是另一套
 * 二十面体细分渲染件，不在本件覆盖范围。
 */
class SphereMeshTest {

    @Test
    fun `顶点数等于 (rings+1) × (segments+1)`() {
        val grid = SphereGrid.build(LodLevel.LOD0, 100f)
        val expected = (LodLevel.LOD0.rings + 1) * (LodLevel.LOD0.segments + 1)
        assertEquals(expected, grid.vertexCount)
        assertEquals(expected * 3, grid.positions.size)
        assertEquals(expected * 3, grid.normals.size)
        assertEquals(expected * 2, grid.uvs.size)
    }

    @Test
    fun `索引数等于 rings × segments × 6`() {
        val grid = SphereGrid.build(LodLevel.LOD0, 100f)
        assertEquals(LodLevel.LOD0.rings * LodLevel.LOD0.segments * 6, grid.indices.size)
    }

    @Test
    fun `所有顶点落在半径 100 的球面上`() {
        val grid = SphereGrid.build(LodLevel.LOD0, 100f)
        for (i in 0 until grid.vertexCount) {
            val x = grid.positions[i * 3]
            val y = grid.positions[i * 3 + 1]
            val z = grid.positions[i * 3 + 2]
            val r = sqrt(x * x + y * y + z * z)
            assertTrue("顶点 $i 半径偏离: $r", abs(r - 100f) < 1e-3f)
        }
    }

    @Test
    fun `法线为单位向量且与位置同向`() {
        val grid = SphereGrid.build(LodLevel.LOD0, 100f)
        for (i in 0 until grid.vertexCount) {
            val nx = grid.normals[i * 3]
            val ny = grid.normals[i * 3 + 1]
            val nz = grid.normals[i * 3 + 2]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("法线 $i 长度偏离: $len", abs(len - 1f) < 1e-3f)

            val px = grid.positions[i * 3]
            val py = grid.positions[i * 3 + 1]
            val pz = grid.positions[i * 3 + 2]
            val radial = sqrt(px * px + py * py + pz * pz)
            if (radial > 1e-6f) {
                assertEquals((px / radial).toDouble(), (nx / len).toDouble(), 1e-5)
            }
        }
    }

    @Test
    fun `北极顶点纬度 90，南极 -90`() {
        val grid = SphereGrid.build(LodLevel.LOD1, 100f)
        val cols = LodLevel.LOD1.segments + 1
        assertEquals(90.0, grid.lats[0], 1e-6)
        assertEquals(-90.0, grid.lats[grid.lats.size - cols], 1e-6)
    }

    @Test
    fun `经度 seam 闭合：u=0 与 u=1 同一位置`() {
        val grid = SphereGrid.build(LodLevel.LOD1, 100f)
        val cols = LodLevel.LOD1.segments + 1
        for (r in 1 until LodLevel.LOD1.rings) {
            val a = r * cols
            val b = a + LodLevel.LOD1.segments
            for (k in 0..2) {
                assertEquals(grid.positions[a * 3 + k], grid.positions[b * 3 + k], 1e-4f)
            }
        }
    }

    @Test
    fun `位移沿法线方向叠加`() {
        val grid = SphereGrid.build(8, 8, 100f) { _, _, _, _, _ -> 5f }
        for (i in 0 until grid.vertexCount) {
            val x = grid.positions[i * 3]
            val y = grid.positions[i * 3 + 1]
            val z = grid.positions[i * 3 + 2]
            val r = sqrt(x * x + y * y + z * z)
            assertTrue("位移后半径应为 105，实际 $r", abs(r - 105f) < 1e-2f)
        }
    }
}
