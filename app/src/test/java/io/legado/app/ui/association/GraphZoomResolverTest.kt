package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关系图缩放档位求解器单测：最小 / 中间 / 最大档、边界等于下界、滞后带内保持、越带降档、
 * 升档立即生效、零 / 负 / 非有限比例拒绝、空档表与非升序档表拒绝、幂等与确定序、单档表、
 * 标签显隐随档、两档抖动序列、非法带宽与野当前档兜底。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断档序号、标签开关、原因码与回带比例。
 */
class GraphZoomResolverTest {

    private val tiers: List<ZoomTier> = GraphZoomLimits.DEFAULT_TIERS

    private fun tier(index: Int): ZoomTier = tiers.first { it.index == index }

    private fun decided(state: GraphZoomState): GraphZoomState.Decided =
        state as GraphZoomState.Decided

    private fun kept(state: GraphZoomState): GraphZoomState.Kept =
        state as GraphZoomState.Kept

    private fun rejected(state: GraphZoomState): GraphZoomState.Rejected =
        state as GraphZoomState.Rejected

    // ── 区间定档 ──

    @Test
    fun `比例落在最小档区间落最小档`() {
        val state = GraphZoomResolver.resolve(scale = 0.5, current = null, tiers = tiers)

        val decided = decided(state)
        assertEquals(0, decided.tier.index)
        assertFalse(decided.tier.showNodeLabel)
        assertFalse(decided.tier.showEdgeLabel)
    }

    @Test
    fun `比例落在中间档区间落中间档`() {
        val state = GraphZoomResolver.resolve(scale = 1.5, current = null, tiers = tiers)

        assertEquals(1, decided(state).tier.index)
    }

    @Test
    fun `比例落在最大档区间落最大档`() {
        val state = GraphZoomResolver.resolve(scale = 2.5, current = null, tiers = tiers)

        assertEquals(2, decided(state).tier.index)
    }

    @Test
    fun `边界等于下界归入该档而非上一档`() {
        val atOne = GraphZoomResolver.resolve(scale = 1.0, current = null, tiers = tiers)
        val atTwo = GraphZoomResolver.resolve(scale = 2.0, current = null, tiers = tiers)

        assertEquals(1, decided(atOne).tier.index)
        assertEquals(2, decided(atTwo).tier.index)
    }

    @Test
    fun `低于首档下界落入最小档`() {
        val custom = listOf(
            ZoomTier(0, 1.0, false, false),
            ZoomTier(1, 2.0, true, false),
        )

        val state = GraphZoomResolver.resolve(scale = 0.6, current = null, tiers = custom)

        assertEquals(0, decided(state).tier.index)
    }

    // ── 滞后与升降档 ──

    @Test
    fun `滞后带内回落保持当前档不降档`() {
        // 最大档下界 2.0，带宽 0.15，保持带下界 1.7；1.8 仍在带内。
        val state = GraphZoomResolver.resolve(scale = 1.8, current = tier(2), tiers = tiers)

        val kept = kept(state)
        assertEquals(2, kept.currentTier.index)
        assertEquals(1.8, kept.scale, 1e-9)
    }

    @Test
    fun `越过滞后带降到目标档`() {
        // 1.5 < 1.7 保持带下界，降档生效到中间档。
        val state = GraphZoomResolver.resolve(scale = 1.5, current = tier(2), tiers = tiers)

        val decided = decided(state)
        assertEquals(1, decided.tier.index)
        assertEquals(1.5, decided.scale, 1e-9)
    }

    @Test
    fun `升档立即生效不设上行滞后`() {
        val state = GraphZoomResolver.resolve(scale = 2.2, current = tier(1), tiers = tiers)

        assertEquals(2, decided(state).tier.index)
    }

    @Test
    fun `同档区间内回写当前档`() {
        val state = GraphZoomResolver.resolve(scale = 1.4, current = tier(1), tiers = tiers)

        assertEquals(1, decided(state).tier.index)
    }

    // ── 拒绝分支 ──

    @Test
    fun `比例为零被拒绝且不静默改写`() {
        val state = GraphZoomResolver.resolve(scale = 0.0, current = null, tiers = tiers)

        val rej = rejected(state)
        assertEquals(ZoomRejectReason.SCALE_NON_POSITIVE, rej.reason)
        assertTrue(rej.detail.contains("0.0"))
    }

    @Test
    fun `负比例被拒绝`() {
        val state = GraphZoomResolver.resolve(scale = -0.8, current = null, tiers = tiers)

        assertEquals(ZoomRejectReason.SCALE_NON_POSITIVE, rejected(state).reason)
    }

    @Test
    fun `NaN 与无穷比例被拒绝`() {
        val nan = GraphZoomResolver.resolve(scale = Double.NaN, current = null, tiers = tiers)
        val inf = GraphZoomResolver.resolve(scale = Double.POSITIVE_INFINITY, current = null, tiers = tiers)

        assertEquals(ZoomRejectReason.SCALE_NON_POSITIVE, rejected(nan).reason)
        assertEquals(ZoomRejectReason.SCALE_NON_POSITIVE, rejected(inf).reason)
    }

    @Test
    fun `空档表被拒绝`() {
        val state = GraphZoomResolver.resolve(scale = 1.5, current = null, tiers = emptyList())

        assertEquals(ZoomRejectReason.EMPTY_TIER_TABLE, rejected(state).reason)
    }

    @Test
    fun `档表下界倒置被拒绝`() {
        val descending = listOf(
            ZoomTier(0, 2.0, true, true),
            ZoomTier(1, 1.0, true, false),
        )

        val state = GraphZoomResolver.resolve(scale = 1.5, current = null, tiers = descending)

        assertEquals(ZoomRejectReason.NON_ASCENDING_TABLE, rejected(state).reason)
    }

    @Test
    fun `档表下界相等被拒绝`() {
        val equal = listOf(
            ZoomTier(0, 1.0, false, false),
            ZoomTier(1, 1.0, true, false),
        )

        val state = GraphZoomResolver.resolve(scale = 1.0, current = null, tiers = equal)

        assertEquals(ZoomRejectReason.NON_ASCENDING_TABLE, rejected(state).reason)
    }

    @Test
    fun `负滞后带宽被拒绝`() {
        val state = GraphZoomResolver.resolve(
            scale = 1.5, current = tier(2), tiers = tiers, band = -0.1,
        )

        assertEquals(ZoomRejectReason.INVALID_BAND, rejected(state).reason)
    }

    @Test
    fun `带宽达到一被拒绝`() {
        val state = GraphZoomResolver.resolve(
            scale = 1.5, current = tier(2), tiers = tiers, band = 1.0,
        )

        assertEquals(ZoomRejectReason.INVALID_BAND, rejected(state).reason)
    }

    // ── 幂等与确定序 ──

    @Test
    fun `同一输入两次求解结果逐字段一致幂等`() {
        val first = GraphZoomResolver.resolve(scale = 1.8, current = tier(2), tiers = tiers)
        val second = GraphZoomResolver.resolve(scale = 1.8, current = tier(2), tiers = tiers)

        assertEquals(first, second)
    }

    @Test
    fun `重复求解档位结论稳定不依赖调用次序`() {
        repeat(3) {
            val state = GraphZoomResolver.resolve(scale = 2.4, current = null, tiers = tiers)
            assertEquals(2, decided(state).tier.index)
        }
    }

    @Test
    fun `档表副本与原表结论一致`() {
        val copy = tiers.map { it.copy() }

        val first = GraphZoomResolver.resolve(scale = 1.5, current = null, tiers = tiers)
        val second = GraphZoomResolver.resolve(scale = 1.5, current = null, tiers = copy)

        assertEquals(first, second)
    }

    // ── 单档表 ──

    @Test
    fun `单档表所有正比例落唯一档`() {
        val single = listOf(ZoomTier(0, 0.0, showNodeLabel = true, showEdgeLabel = true))

        val low = GraphZoomResolver.resolve(scale = 0.2, current = null, tiers = single)
        val high = GraphZoomResolver.resolve(scale = 5.0, current = null, tiers = single)

        assertEquals(0, decided(low).tier.index)
        assertEquals(0, decided(high).tier.index)
    }

    // ── 标签显隐随档 ──

    @Test
    fun `标签显隐开关随档位逐级放开`() {
        val low = decided(GraphZoomResolver.resolve(0.4, null, tiers))
        val mid = decided(GraphZoomResolver.resolve(1.4, null, tiers))
        val high = decided(GraphZoomResolver.resolve(2.4, null, tiers))

        assertFalse(low.tier.showNodeLabel)
        assertFalse(low.tier.showEdgeLabel)
        assertTrue(mid.tier.showNodeLabel)
        assertFalse(mid.tier.showEdgeLabel)
        assertTrue(high.tier.showNodeLabel)
        assertTrue(high.tier.showEdgeLabel)
    }

    // ── 抖动序列 ──

    @Test
    fun `两档抖动序列带内保持越带降档回升立即生效`() {
        // 起点最大档。
        var state: GraphZoomState = GraphZoomResolver.resolve(2.5, null, tiers)
        assertEquals(2, decided(state).tier.index)

        // 两次回落仍在滞后带内，保持最大档。
        state = GraphZoomResolver.resolve(1.8, tier(2), tiers)
        assertEquals(2, kept(state).currentTier.index)
        state = GraphZoomResolver.resolve(1.75, tier(2), tiers)
        assertEquals(2, kept(state).currentTier.index)

        // 跌破保持带，降到中间档。
        state = GraphZoomResolver.resolve(1.5, tier(2), tiers)
        assertEquals(1, decided(state).tier.index)

        // 回升进入最大档区间，升档立即生效。
        state = GraphZoomResolver.resolve(2.1, tier(1), tiers)
        assertEquals(2, decided(state).tier.index)
    }

    // ── 首观察与野当前档 ──

    @Test
    fun `首观察无当前档直接定档不设滞后`() {
        val state = GraphZoomResolver.resolve(scale = 0.9, current = null, tiers = tiers)

        assertEquals(0, decided(state).tier.index)
    }

    @Test
    fun `当前档不在档表内按目标档定档不沿用野档`() {
        val stray = ZoomTier(index = 99, lowerBound = 9.0, showNodeLabel = true, showEdgeLabel = true)

        val state = GraphZoomResolver.resolve(scale = 1.5, current = stray, tiers = tiers)

        assertEquals(1, decided(state).tier.index)
    }
}
