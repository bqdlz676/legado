package io.legado.app.core.host.shelfpteroma

import io.legado.app.core.host.shelfpteroma.PteromaEvent
import io.legado.app.core.host.shelfpteroma.PteromaHost
import io.legado.app.core.host.shelfpteroma.PteromaStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翼墙单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM，不读文件系统、网络与系统时钟。
 */
class ShelfpteromaHostTest {

    @Test
    fun `判据1 段数低于下限钳到1并计钳制`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(0))
        assertEquals(1, host.state.spec.wingBays)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据1 段数高于上限钳到24并计钳制`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(99))
        assertEquals(24, host.state.spec.wingBays)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据2 内缩低于下限钳到0并计钳制`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetInset(-5f))
        assertEquals(0f, host.state.spec.panelInsetMm, 1e-6f)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据2 内缩高于上限钳到40并计钳制`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetInset(80f))
        assertEquals(40f, host.state.spec.panelInsetMm, 1e-6f)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `判据3 满段满内缩稳定度为1`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(24))
        host.dispatch(PteromaEvent.SetInset(40f))
        assertEquals(1f, host.state.stability, 1e-6f)
    }

    @Test
    fun `判据3 半段半内缩稳定度为0点5`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(12))
        host.dispatch(PteromaEvent.SetInset(20f))
        assertEquals(0.5f, host.state.stability, 1e-6f)
    }

    @Test
    fun `判据4 内缩低于4判鼓凸并计数`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetInset(2f))
        assertTrue(host.state.bulging)
        assertEquals(1, host.stats.bulgingCount)
    }

    @Test
    fun `判据4 内缩达到4不鼓凸`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetInset(4f))
        assertFalse(host.state.bulging)
    }

    @Test
    fun `判据5 重复相同段数计幂等`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(8))
        host.dispatch(PteromaEvent.SetBays(8))
        assertEquals(1, host.stats.idempotentCount)
    }

    @Test
    fun `判据6 初始为Empty态`() {
        val host = PteromaHost()
        assertEquals(PteromaStage.Empty, host.stage)
    }

    @Test
    fun `判据6 干净取值落Ready态`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(12))
        host.dispatch(PteromaEvent.SetInset(20f))
        assertEquals(PteromaStage.Ready, host.stage)
    }

    @Test
    fun `判据6 有钳制落Degraded态`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(99))
        assertEquals(PteromaStage.Degraded, host.stage)
    }

    @Test
    fun `复位回到Empty且事件统计不清零`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(8))
        host.dispatch(PteromaEvent.Reset)
        assertEquals(PteromaStage.Empty, host.stage)
        assertEquals(2, host.stats.eventTotal)
        assertEquals(1, host.state.spec.wingBays)
        assertEquals(0f, host.state.spec.panelInsetMm, 1e-6f)
        // Reset 清空后按下限推导稳定度：1/24×0.5 + 0/40×0.5 = 1/48 ≈ 0.020833，非归零。
        assertEquals(0.020833334f, host.state.stability, 1e-6f)
    }

    @Test
    fun `内缩NaN落Failed并拒收后续常规事件`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetInset(Float.NaN))
        assertEquals(PteromaStage.Failed, host.stage)
        host.dispatch(PteromaEvent.SetBays(3))
        // fail 本身计一次 rejected，Failed 下再拒一次；Reset 不记 rejected。共 2。
        assertEquals(2, host.stats.rejectedCount)
        host.dispatch(PteromaEvent.Reset)
        assertEquals(PteromaStage.Empty, host.stage)
    }

    @Test
    fun `内缩无穷大落Failed并计拒收`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetInset(Float.POSITIVE_INFINITY))
        assertEquals(PteromaStage.Failed, host.stage)
        assertEquals(1, host.stats.rejectedCount)
        // -∞ 同为非有限，同样拒收
        host.dispatch(PteromaEvent.Reset)
        host.dispatch(PteromaEvent.SetInset(Float.NEGATIVE_INFINITY))
        assertEquals(PteromaStage.Failed, host.stage)
    }

    // 主路径：段数等于下限 1 不钳制，回读段数，不计 clamped（鼓凸标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `bays equal lower bound clamps neither`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(1))
        assertEquals(1, host.state.spec.wingBays)
        assertEquals(0, host.stats.clampedCount)
    }

    // 边界：内缩等于上限 40mm 不钳制，回读内缩，不计 clamped。
    @Test
    fun `inset equal upper bound clamps neither`() {
        val host = PteromaHost()
        host.dispatch(PteromaEvent.SetBays(24))
        host.dispatch(PteromaEvent.SetInset(40f))
        assertEquals(40f, host.state.spec.panelInsetMm, 1e-6f)
        assertEquals(0, host.stats.clampedCount)
    }
}
