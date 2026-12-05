package io.legado.app.ui.map.view.astro

import io.legado.app.ui.map.host.EraPhase
import io.legado.app.ui.map.host.EraState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-236 [EraSliderVisualPlan] 单测：防抖 ≥80ms、拖动不重建 marker 集合、只改可见性、三态兜底。
 * 纯 JVM：时钟口径沿用 host 冻结常量，不读系统时钟。
 */
class EraSliderVisualPlanTest {

    private val markerIds = listOf("m1", "m2", "m3")

    private fun ready() = EraState.empty().copy(
        phase = EraPhase.READY,
        year = 618,
        dynasty = "唐",
        visibleMarks = 2,
        message = null,
    )

    @Test
    fun `空态控件禁用 提示可见 槽位全隐`() {
        val frame = EraSliderVisualPlan.build(EraState.empty(), markerIds)
        assertFalse(frame.enabled)
        assertTrue(frame.showMessage)
        assertTrue(frame.slots.all { !it.visible })
    }

    @Test
    fun `就绪态控件启用 可见标注数透传`() {
        val frame = EraSliderVisualPlan.build(ready(), markerIds)
        assertTrue(frame.enabled)
        assertEquals(2, frame.visibleMarks)
    }

    @Test
    fun `防抖窗口内 79ms 不放行`() {
        assertFalse(EraSliderVisualPlan.shouldCommitDrag(0L, 79L))
    }

    @Test
    fun `防抖边界 80ms 放行`() {
        assertTrue(EraSliderVisualPlan.shouldCommitDrag(0L, 80L))
    }

    @Test
    fun `防抖窗口外 81ms 放行`() {
        assertTrue(EraSliderVisualPlan.shouldCommitDrag(0L, 81L))
    }

    @Test
    fun `拖动前后 marker 序列逐位相等 不重建集合`() {
        val before = listOf("m1", "m2", "m3")
        val after = listOf("m1", "m2", "m3")
        assertTrue(EraSliderVisualPlan.markerSequenceUnchanged(before, after))
    }

    @Test
    fun `可见槽位数与可见标注数一致`() {
        val frame = EraSliderVisualPlan.build(ready(), markerIds)
        assertEquals(2, EraSliderVisualPlan.visibleSlotCount(frame.slots))
    }

    @Test
    fun `拖动中标记位透传到帧`() {
        val dragging = ready().copy(dragging = true)
        val frame = EraSliderVisualPlan.build(dragging, markerIds)
        assertTrue(frame.dragging)
    }

    @Test
    fun `失败态保留上一帧定位年`() {
        val failed = EraState.empty().copy(year = 1368, phase = EraPhase.FAILED, message = "坐标包缺失")
        val frame = EraSliderVisualPlan.build(failed, markerIds)
        assertEquals(1368, frame.year)
    }

    @Test
    fun `年份标签 0 年回落占位符`() {
        assertEquals("—", EraSliderVisualPlan.yearLabel(0))
    }

    @Test
    fun `年份标签正数落公元年`() {
        assertEquals("公元 618 年", EraSliderVisualPlan.yearLabel(618))
    }

    @Test
    fun `朝代名空回落占位文案`() {
        assertEquals("朝代未解得", EraSliderVisualPlan.dynastyLabel(""))
    }

    @Test
    fun `加载态提示可见 槽位全隐`() {
        val frame = EraSliderVisualPlan.build(EraState.loading(ready()), markerIds)
        assertTrue(frame.showMessage)
        assertTrue(frame.slots.all { !it.visible })
    }

    @Test
    fun `槽位 id 顺序与入参一致`() {
        val frame = EraSliderVisualPlan.build(ready(), markerIds)
        assertEquals(markerIds, frame.slots.map { it.id })
    }

    @Test
    fun `防抖常量口径不低于 80ms 就绪态提示隐藏`() {
        assertTrue(EraSliderVisualPlan.MIN_INTERVAL_MS >= 80L)
        assertFalse(EraSliderVisualPlan.build(ready(), markerIds).showMessage)
    }
}
