package io.legado.app.core.host.meshholeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底宿主测试：覆盖六类情形、规范化区间、修补标记与幂等。 */
class MeshHoleHostTest {

    private val host = MeshHoleHost()
    private val stats = MeshHoleStats()

    @Test
    fun `空筛框归入 EMPTY_FRAME 且三字段被兜底修补`() {
        val result = host.fromEmpty()
        assertEquals(MeshHoleKind.EMPTY_FRAME, result.kind)
        assertTrue(result.patches.diameterPatched)
        assertTrue(result.patches.depthPatched)
        assertTrue(result.patches.meshPatched)
    }

    @Test
    fun `零目数归入 ZERO_MESH 且目数被兜底修补`() {
        val result = host.fromZeroMesh()
        assertEquals(MeshHoleKind.ZERO_MESH, result.kind)
        assertTrue(result.patches.meshPatched)
        assertFalse(result.patches.diameterPatched)
    }

    @Test
    fun `负筛径归入 NEGATIVE_DIAMETER 且直径被兜底修补`() {
        val result = host.fromNegativeDiameter()
        assertEquals(MeshHoleKind.NEGATIVE_DIAMETER, result.kind)
        assertTrue(result.patches.diameterPatched)
    }

    @Test
    fun `全 NaN 归入 ALL_NAN 且三字段均被兜底修补`() {
        val result = host.fromAllNaN()
        assertEquals(MeshHoleKind.ALL_NAN, result.kind)
        assertEquals(3, result.patches.patchedCount)
    }

    @Test
    fun `极巨入参归入 OVER_LIMIT`() {
        val result = host.fromHuge()
        assertEquals(MeshHoleKind.OVER_LIMIT, result.kind)
    }

    @Test
    fun `极微入参归入 UNDER_LIMIT`() {
        val result = host.fromTiny()
        assertEquals(MeshHoleKind.UNDER_LIMIT, result.kind)
    }

    @Test
    fun `正常入参归入 NORMAL 且无修补标记`() {
        val result = host.resolve(MeshHoleInput(300.0, 45.0, 24.0))
        assertEquals(MeshHoleKind.NORMAL, result.kind)
        assertFalse(result.isPatched)
        assertEquals(0, result.patches.patchedCount)
    }

    @Test
    fun `兜底输出全部落在工艺区间内不引入新越界`() {
        val results = listOf(
            host.fromEmpty(),
            host.fromZeroMesh(),
            host.fromNegativeDiameter(),
            host.fromAllNaN(),
            host.fromHuge(),
            host.fromTiny()
        )
        assertTrue(stats.normalizedInRange(results))
    }

    @Test
    fun `兜底输出字段全部有限永不为 null`() {
        val results = host.resolveAll(
            listOf(
                MeshHoleInput(0.0, 0.0, 0.0),
                MeshHoleInput(Double.NaN, Double.NaN, Double.NaN)
            )
        )
        assertTrue(stats.noNullFinite(results))
    }

    @Test
    fun `六类兜底情形在一批结果中全部覆盖`() {
        val results = listOf(
            host.fromEmpty(),
            host.fromZeroMesh(),
            host.fromNegativeDiameter(),
            host.fromAllNaN(),
            host.fromHuge(),
            host.fromTiny()
        )
        assertTrue(host.allKindsCovered(results))
    }

    @Test
    fun `同一入参连走两次兜底归类与规范化值等值即幂等`() {
        val inputs = listOf(
            MeshHoleInput(0.0, 0.0, 0.0),
            MeshHoleInput(-30.0, 20.0, 12.0),
            MeshHoleInput(2000.0, 50.0, 300.0)
        )
        assertTrue(stats.isIdempotent(host, inputs))
    }

    @Test
    fun `单参 NaN 归入低于下限并触发该字段修补`() {
        val result = host.resolve(MeshHoleInput(Double.NaN, 45.0, 24.0))
        assertEquals(MeshHoleKind.UNDER_LIMIT, result.kind)
        assertTrue(result.patches.diameterPatched)
    }

    @Test
    fun `空批次汇总全零且不抛异常`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.patchRate(emptyList()), 1e-9)
    }

    @Test
    fun `兜底介入率按非 NORMAL 批次计算`() {
        val results = listOf(
            host.resolve(MeshHoleInput(300.0, 45.0, 24.0)),
            host.fromHuge()
        )
        assertEquals(0.5, stats.patchRate(results), 1e-9)
    }

    @Test
    fun `字段修补分布按直径深度目数分列`() {
        val results = listOf(host.fromAllNaN(), host.fromZeroMesh())
        val breakdown = stats.patchFieldBreakdown(results)
        // 依同件多数用例口径：零目数仅目数被兜底修补（零目兄弟用例断言 diameterPatched=false 同向），直径/深度各计 1，目数计 2。
        assertEquals(1, breakdown["diameter"])
        assertEquals(1, breakdown["depth"])
        assertEquals(2, breakdown["mesh"])
    }

    @Test
    fun `规范化筛面面积为正`() {
        val result = host.fromTiny()
        assertTrue(result.areaMm2 > 0.0)
    }

    @Test
    fun `分类计数未出现的情形记零`() {
        val results = listOf(host.fromHuge())
        val counts = stats.kindCounts(results)
        assertEquals(1, counts[MeshHoleKind.OVER_LIMIT])
        assertEquals(0, counts[MeshHoleKind.ZERO_MESH])
    }

    @Test
    fun `批量兜底条数与入参一致`() {
        val inputs = listOf(
            MeshHoleInput(300.0, 45.0, 24.0),
            MeshHoleInput(1.0, 2.0, 0.5)
        )
        assertEquals(2, host.resolveAll(inputs).size)
    }

    @Test
    fun `mesh band boundary values map by threshold`() {
        assertEquals("粗", stats.meshBand(3.0))
        assertEquals("中", stats.meshBand(12.0))
        assertEquals("细", stats.meshBand(40.0))
        assertEquals("未知", stats.meshBand(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `kind rate returns zero for empty batch`() {
        assertEquals(0.0, stats.kindRate(emptyList(), MeshHoleKind.NORMAL), 1e-9)
    }

    @Test
    fun `most patched kind returns null for empty batch`() {
        assertTrue(stats.mostPatchedKind(emptyList()) == null)
    }

    @Test
    fun `lower bound legal values classify normal`() {
        val result = host.resolve(MeshHoleInput(60.0, 15.0, 4.0))
        assertEquals(MeshHoleKind.NORMAL, result.kind)
        assertEquals(0, result.patches.patchedCount)
    }

    @Test
    fun `below lower bound diameter falls under limit`() {
        val result = host.resolve(MeshHoleInput(59.9, 45.0, 24.0))
        assertEquals(MeshHoleKind.UNDER_LIMIT, result.kind)
    }

    @Test
    fun `invalid field names empty for normal input`() {
        val result = host.resolve(MeshHoleInput(300.0, 45.0, 24.0))
        assertTrue(host.invalidFieldNames(result.input).isEmpty())
        assertTrue(host.patchedFieldNames(result).isEmpty())
    }
}
