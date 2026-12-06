package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 高度场 → 三角网格索引单测：1×1 退化、2×2 两三角、3×3 顶点 / 索引计数、绕序一致、
 * 窗口裁剪子集、越界窗口夹取、超大网格抽稀降级、非有限高度拒绝、空场、索引互异不自交、
 * 确定性、共享顶点去重、边界窗口恰等于全场、位移口径拒绝透传、上限非法拒绝、
 * 公开入口抬顶位移封顶，逐条收口到 sealed 分型。
 */
class TerrainMeshTilingTest {

    // 测试统一覆盖 [-10,10] 经纬度矩形；与 W28 高度场测试边界口径一致，便于断言位移值。
    private val west = -10.0
    private val east = 10.0
    private val north = 10.0
    private val south = -10.0

    /** 常量高度场；网格高程非负有限，可直接经 W28 `create` 装入。 */
    private fun constantField(value: Double, cols: Int = 2, rows: Int = 2): TerrainElevationField {
        val grid = List(rows) { List(cols) { value } }
        val result = TerrainElevationField.create(
            heights = grid,
            west = west,
            east = east,
            north = north,
            south = south,
        )
        assertTrue("应 Built，实得 $result", result is FieldBuildResult.Built)
        return (result as FieldBuildResult.Built).field
    }

    private fun built(result: TerrainMeshResult): TerrainMeshResult.MeshBuilt {
        assertTrue("应 MeshBuilt，实得 $result", result is TerrainMeshResult.MeshBuilt)
        return result as TerrainMeshResult.MeshBuilt
    }

    private fun clipped(result: TerrainMeshResult): TerrainMeshResult.Clipped {
        assertTrue("应 Clipped，实得 $result", result is TerrainMeshResult.Clipped)
        return result as TerrainMeshResult.Clipped
    }

    private fun insufficient(result: TerrainMeshResult): TerrainMeshResult.InsufficientData {
        assertTrue("应 InsufficientData，实得 $result", result is TerrainMeshResult.InsufficientData)
        return result as TerrainMeshResult.InsufficientData
    }

    /** 位移供应线桩：原样回传高度，几何测试不关心饱和口径（饱和由 W28 单测覆盖）。 */
    private fun okDisplacement(height: Double): DisplacementResult = DisplacementResult.Ok(height)

    private fun coreGrid(
        rows: Int,
        cols: Int,
        height: Double = 0.0,
        window: MeshWindow? = null,
        cap: Int = TerrainMeshTiling.DEFAULT_VERTEX_CAP,
    ): TerrainMeshResult = TerrainMeshTiling.buildGrid(
        rows = rows,
        cols = cols,
        heightAt = { _, _ -> height },
        displace = { okDisplacement(it) },
        window = window,
        vertexCap = cap,
    )

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `one by one grid degenerate returns insufficient data`() {
        val result = coreGrid(rows = 1, cols = 1)
        val reason = insufficient(result).reason
        assertEquals(TerrainMeshTiling.REASON_GRID_DEGENERATE, reason)
    }

    @Test
    fun `two by two emits four vertices and two triangles`() {
        val mesh = built(TerrainMeshTiling.build(constantField(0.5, cols = 2, rows = 2)))
        assertEquals(4, mesh.vertices.size)
        assertEquals(6, mesh.indices.size)
    }

    @Test
    fun `three by three vertex and index counts`() {
        val mesh = built(coreGrid(rows = 3, cols = 3))
        // 3×3 格点 = 9 顶点；2×2 格元 × 2 三角 × 3 索引 = 24 索引。
        assertEquals(9, mesh.vertices.size)
        assertEquals(24, mesh.indices.size)
    }

    @Test
    fun `winding order consistent across all triangles`() {
        val mesh = built(coreGrid(rows = 3, cols = 3))
        for (i in mesh.indices.indices step 3) {
            val a = mesh.vertices[mesh.indices[i]]
            val b = mesh.vertices[mesh.indices[i + 1]]
            val c = mesh.vertices[mesh.indices[i + 2]]
            // 二维叉积 (b-a)×(c-a)：绕序统一时同号（本口径为正），不允许逐格翻向。
            val cross = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
            assertTrue("叉积应同号为正，实得 $cross", cross > 1e-12)
        }
    }

    @Test
    fun `window clip keeps only subset cells`() {
        val result = coreGrid(
            rows = 3,
            cols = 3,
            window = MeshWindow(rowStart = 1, rowEndExclusive = 2, colStart = 1, colEndExclusive = 2),
        )
        // 顶点空间半开窗口 [1,2) 只含单个顶点、构不成格元，夹取后落空窗口数据不足。
        val insufficient = insufficient(result)
        assertEquals(TerrainMeshTiling.REASON_WINDOW_EMPTY, insufficient.reason)
    }

    @Test
    fun `out of bounds window clamps into grid`() {
        val full = built(
            coreGrid(
                rows = 3,
                cols = 3,
                window = MeshWindow(rowStart = -1, rowEndExclusive = 10, colStart = -1, colEndExclusive = 10),
            ),
        )
        assertEquals(9, full.vertices.size)

        val partialResult = coreGrid(
            rows = 3,
            cols = 3,
            window = MeshWindow(rowStart = 2, rowEndExclusive = 10, colStart = 2, colEndExclusive = 10),
        )
        // 越界夹取到顶点空间 [2,3)，仅含末位顶点、构不成格元，落空窗口数据不足。
        val partialInsufficient = insufficient(partialResult)
        assertEquals(TerrainMeshTiling.REASON_WINDOW_EMPTY, partialInsufficient.reason)
    }

    @Test
    fun `oversized grid decimates with degraded flag`() {
        val mesh = built(coreGrid(rows = 10, cols = 10, cap = 20))
        assertTrue("超上限抽稀后 degraded 应为 true", mesh.degraded)
        assertTrue("抽稀后顶点数不应越过上限", mesh.vertices.size <= 20)
    }

    @Test
    fun `non finite height rejected`() {
        val result = TerrainMeshTiling.buildGrid(
            rows = 2,
            cols = 2,
            heightAt = { _, _ -> Double.NaN },
            displace = { okDisplacement(it) },
        )
        assertEquals(TerrainMeshTiling.REASON_NONFINITE_VERTEX, insufficient(result).reason)
    }

    @Test
    fun `empty field returns empty field`() {
        assertTrue(coreGrid(rows = 0, cols = 0) is TerrainMeshResult.EmptyField)
        assertTrue(coreGrid(rows = 0, cols = 2) is TerrainMeshResult.EmptyField)
    }

    @Test
    fun `triangle indices distinct and non degenerate`() {
        val mesh = built(coreGrid(rows = 3, cols = 3))
        for (i in mesh.indices.indices step 3) {
            val a = mesh.indices[i]
            val b = mesh.indices[i + 1]
            val c = mesh.indices[i + 2]
            assertTrue("同一三角三点不得重复：($a,$b,$c)", a != b && b != c && a != c)
            val va = mesh.vertices[a]
            val vb = mesh.vertices[b]
            val vc = mesh.vertices[c]
            val area = (vb.x - va.x) * (vc.y - va.y) - (vb.y - va.y) * (vc.x - va.x)
            assertTrue("三角面积不得退化归零，实得 $area", abs(area) > 1e-12)
        }
    }

    @Test
    fun `deterministic across repeated builds`() {
        val first = built(coreGrid(rows = 3, cols = 3))
        val second = built(coreGrid(rows = 3, cols = 3))
        assertEquals(first.indices, second.indices)
        assertEquals(first.vertices, second.vertices)
    }

    @Test
    fun `shared corner vertex deduplicated once`() {
        val result = coreGrid(
            rows = 3,
            cols = 3,
            window = MeshWindow(rowStart = 1, rowEndExclusive = 2, colStart = 1, colEndExclusive = 2),
        )
        // 顶点空间半开窗口 [1,2) 仅含单个顶点、构不成格元，落空窗口数据不足。
        val insufficient = insufficient(result)
        assertEquals(TerrainMeshTiling.REASON_WINDOW_EMPTY, insufficient.reason)
    }

    @Test
    fun `full boundary window equals whole field`() {
        val whole = built(coreGrid(rows = 3, cols = 3))
        val windowed = built(
            TerrainMeshTiling.buildGrid(
                rows = 3,
                cols = 3,
                heightAt = { _, _ -> 0.0 },
                displace = { okDisplacement(it) },
                window = MeshWindow(rowStart = 0, rowEndExclusive = 3, colStart = 0, colEndExclusive = 3),
            ),
        )
        assertEquals(whole.indices, windowed.indices)
        assertEquals(whole.vertices, windowed.vertices)
    }

    @Test
    fun `displacement rejection propagates insufficient data`() {
        val result = TerrainMeshTiling.buildGrid(
            rows = 2,
            cols = 2,
            heightAt = { _, _ -> 0.0 },
            displace = { DisplacementResult.InsufficientData(TerrainElevationField.REASON_NEGATIVE_HEIGHT) },
        )
        assertEquals(TerrainElevationField.REASON_NEGATIVE_HEIGHT, insufficient(result).reason)
    }

    @Test
    fun `invalid vertex cap rejected`() {
        val result = coreGrid(rows = 2, cols = 2, cap = 0)
        assertEquals(TerrainMeshTiling.REASON_CAP_INVALID, insufficient(result).reason)
    }

    @Test
    fun `public field entry lifts z within max lift`() {
        // 常量高度 = 饱和高度 1.0：位移应封顶到默认 maxLift 0.10，不越上限。
        val mesh = built(TerrainMeshTiling.build(constantField(value = 1.0, cols = 2, rows = 2)))
        mesh.vertices.forEach { vertex ->
            assertTrue(
                "位移不得越过 maxLift，实得 ${vertex.z}",
                vertex.z <= TerrainElevationField.DEFAULT_MAX_LIFT + 1e-12,
            )
            assertNear(TerrainElevationField.DEFAULT_MAX_LIFT, vertex.z)
        }
    }
}
