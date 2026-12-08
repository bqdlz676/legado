package io.legado.app.core.nightdim

import io.legado.app.core.nightdim.auto.AmbientSample
import io.legado.app.core.nightdim.auto.AutoDimFallback
import io.legado.app.core.nightdim.auto.AutoDimHysteresis
import io.legado.app.core.nightdim.auto.AutoDimPlanner
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * auto 子包验收：中位数映射、空样本兜底、滞后阈值、lastGood 回退。
 */
class AutoDimPlannerTest {

    private val nowMs = 4000L

    @Test
    fun `空样本回退到满档亮度 100`() {
        assertEquals(100, AutoDimPlanner.plan(emptyList(), nowMs))
    }

    @Test
    fun `单样本参考照度映射到满档亮度`() {
        val samples = listOf(AmbientSample(1000f, 1000L))
        assertEquals(100, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `三样本取中位数映射亮度`() {
        val samples = listOf(
            AmbientSample(100f, 1000L),
            AmbientSample(500f, 2000L),
            AmbientSample(900f, 3000L)
        )
        assertEquals(50, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `只取最近三个样本最旧样本被忽略`() {
        val samples = listOf(
            AmbientSample(1000f, 1000L),
            AmbientSample(200f, 2000L),
            AmbientSample(300f, 3000L),
            AmbientSample(400f, 4000L)
        )
        assertEquals(30, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `晚于 nowMs 的未来样本作为脏数据丢弃`() {
        val samples = listOf(
            AmbientSample(900f, 5000L),
            AmbientSample(100f, 1000L)
        )
        assertEquals(10, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `零照度映射到最低亮度 0`() {
        val samples = listOf(AmbientSample(0f, 1000L))
        assertEquals(0, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `超高照度亮度封顶 100`() {
        val samples = listOf(AmbientSample(2000f, 1000L))
        assertEquals(100, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `双样本中位数取两项均值`() {
        val samples = listOf(
            AmbientSample(200f, 1000L),
            AmbientSample(400f, 2000L)
        )
        assertEquals(30, AutoDimPlanner.plan(samples, nowMs))
    }

    @Test
    fun `滞后死区内差值保持当前亮度防抖`() {
        assertEquals(40, AutoDimHysteresis.next(40, 42))
    }

    @Test
    fun `滞后边界差值等于阈值仍保持当前亮度`() {
        assertEquals(40, AutoDimHysteresis.next(40, 45, threshold = 5))
    }

    @Test
    fun `差值超出滞后阈值切换到目标亮度`() {
        assertEquals(50, AutoDimHysteresis.next(40, 50, threshold = 5))
    }

    @Test
    fun `无有效样本回退到 lastGood`() {
        assertEquals(60, AutoDimFallback.decide(0, 60))
    }

    @Test
    fun `lastGood 为负夹紧到 0`() {
        assertEquals(0, AutoDimFallback.decide(0, -5))
    }

    @Test
    fun `lastGood 超出 100 夹紧到 100`() {
        assertEquals(100, AutoDimFallback.decide(0, 120))
    }
}
