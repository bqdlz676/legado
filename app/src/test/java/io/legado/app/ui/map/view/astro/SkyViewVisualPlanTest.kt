package io.legado.app.ui.map.view.astro

import io.legado.app.ui.map.host.SkyPhase
import io.legado.app.ui.map.host.SkyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-234 [SkyViewVisualPlan] 单测：三态渲染落点、稀疏 1/8、网格兜底、坐标透传。
 * 纯 JVM：不引 Compose / Android 类型，不跑时钟。
 */
class SkyViewVisualPlanTest {

    private fun ready(visibleStars: Int) = SkyState.empty().copy(
        phase = SkyPhase.READY,
        visibleStars = visibleStars,
        message = null,
    )

    @Test
    fun `空态网格可见 星槽为空 提示可见`() {
        val frame = SkyViewVisualPlan.build(SkyState.empty())
        assertTrue(frame.showGrid)
        assertTrue(frame.slots.isEmpty())
        assertTrue(frame.showMessage)
    }

    @Test
    fun `空态提示文案非空`() {
        val frame = SkyViewVisualPlan.build(SkyState.empty())
        assertNotNull(frame.message)
        assertTrue(frame.message!!.isNotBlank())
    }

    @Test
    fun `空态网格行列数落在最小最大区间`() {
        val frame = SkyViewVisualPlan.build(SkyState.empty())
        assertTrue(frame.gridRows in SkyViewVisualPlan.GRID_MIN..SkyViewVisualPlan.GRID_MAX)
        assertTrue(frame.gridCols in SkyViewVisualPlan.GRID_MIN..SkyViewVisualPlan.GRID_MAX)
    }

    @Test
    fun `加载态网格与提示保持可见`() {
        val frame = SkyViewVisualPlan.build(SkyState.loading(SkyState.empty()))
        assertTrue(frame.showGrid)
        assertTrue(frame.showMessage)
    }

    @Test
    fun `加载态按 1 比 8 稀疏取星`() {
        val loading = SkyState.loading(ready(64))
        val frame = SkyViewVisualPlan.build(loading)
        assertEquals(8, frame.slots.size)
    }

    @Test
    fun `稀疏配额 0 与不足 8 回落 0 足额取整除`() {
        assertEquals(0, SkyViewVisualPlan.sparseQuota(0))
        assertEquals(0, SkyViewVisualPlan.sparseQuota(7))
        assertEquals(8, SkyViewVisualPlan.sparseQuota(64))
    }

    @Test
    fun `就绪态网格隐藏 提示隐藏`() {
        val frame = SkyViewVisualPlan.build(ready(32))
        assertFalse(frame.showGrid)
        assertFalse(frame.showMessage)
    }

    @Test
    fun `就绪态星槽数等于可见星数`() {
        val frame = SkyViewVisualPlan.build(ready(32))
        assertEquals(32, frame.slots.size)
        assertEquals(32, frame.visibleStars)
    }

    @Test
    fun `就绪态清空提示文案`() {
        val frame = SkyViewVisualPlan.build(ready(32))
        assertNull(frame.message)
    }

    @Test
    fun `失败态网格可见 原因上屏 星槽为空`() {
        val frame = SkyViewVisualPlan.build(SkyState.failed("星表读取超时"))
        assertTrue(frame.showGrid)
        assertEquals("星表读取超时", frame.message)
        assertTrue(frame.slots.isEmpty())
    }

    @Test
    fun `失败态保留网格兜底 禁空白`() {
        val frame = SkyViewVisualPlan.build(SkyState.failed("星表读取超时"))
        assertTrue(frame.showGrid)
        assertTrue(frame.gridRows >= SkyViewVisualPlan.GRID_MIN)
    }

    @Test
    fun `视场角极小网格钳到最小值`() {
        assertEquals(SkyViewVisualPlan.GRID_MIN, SkyViewVisualPlan.gridCount(1f))
    }

    @Test
    fun `视场角极大网格钳到最大值`() {
        assertEquals(SkyViewVisualPlan.GRID_MAX, SkyViewVisualPlan.gridCount(180f))
    }

    @Test
    fun `坐标标签含赤经赤纬与视场角`() {
        val label = SkyViewVisualPlan.coordinateLabel(120.5f, -20.25f, 45f)
        assertTrue(label.contains("RA"))
        assertTrue(label.contains("Dec"))
        assertTrue(label.contains("视场"))
    }

    @Test
    fun `星槽排布确定性 同输入逐位相等 赤经归一`() {
        val first = SkyViewVisualPlan.slotsFor(10)
        val second = SkyViewVisualPlan.slotsFor(10)
        assertEquals(first, second)
        assertTrue(first.all { it.ra >= 0f && it.ra < 360f })
    }
}
