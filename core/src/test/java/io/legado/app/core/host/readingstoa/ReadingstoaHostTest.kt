package io.legado.app.core.host.readingstoa

import io.legado.app.core.host.readingstoa.ReadingstoaEvent
import io.legado.app.core.host.readingstoa.ReadingstoaHost
import io.legado.app.core.host.readingstoa.ReadingstoaMark
import io.legado.app.core.host.readingstoa.ReadingstoaStage
import io.legado.app.core.host.readingstoa.ReadingstoaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读柱廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingstoaHostTest {

    @Test
    fun `fresh host starts empty with zero shade walk and no stuffiness`() {
        val h = ReadingstoaHost()
        assertEquals(ReadingstoaStage.Empty, h.stage)
        assertEquals(0f, h.state.shadeWalk, 1e-4f)
        assertFalse(h.state.stuffy)
    }

    @Test
    fun `set bays seeds condition and leaves host non empty`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        assertTrue(h.stage != ReadingstoaStage.Empty)
        assertEquals(10, h.state.spec.bayCount)
    }

    @Test
    fun `full bays and full eave reach full shade walk without stuffiness`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(40))
        h.dispatch(ReadingstoaEvent.SetEave(8000))
        // 40/40×0.4 + 8000/8000×0.6 = 0.4 + 0.6 = 1.0。开间事件以檐高初值 2000<2500
        // 先触闷热置位粘性降级；后续檐高 8000 虽不闷热，degraded 不回清，阶段保持 Degraded。
        assertEquals(1f, h.state.shadeWalk, 1e-4f)
        assertFalse(h.state.stuffy)
        assertEquals(ReadingstoaStage.Degraded, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `low eave is flagged stuffy`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(2200))
        // 10/40×0.4 + 2200/8000×0.6 = 0.1 + 0.165 = 0.265；2200 < 2500 判闷热。
        // 闷热归檐高 setter：开间事件不计数，仅檐高落定时累计一次，故 stuffyCount=1。
        assertEquals(0.265f, h.state.shadeWalk, 1e-3f)
        assertTrue(h.state.stuffy)
        assertEquals(1, h.stats.stuffyCount)
        assertEquals(ReadingstoaMark.STUFFY, h.lastMark)
        assertEquals(ReadingstoaStage.Degraded, h.stage)
    }

    @Test
    fun `bays reseat after stuffy does not double count stuffy`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(2200))
        assertEquals(1, h.stats.stuffyCount)
        // 开间重设：闷热持续，计数不再增加。
        h.dispatch(ReadingstoaEvent.SetBays(12))
        assertEquals(1, h.stats.stuffyCount)
        assertTrue(h.state.stuffy)
    }

    @Test
    fun `eave exactly twenty five hundred does not stuffy`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(2500))
        // 10/40×0.4 + 2500/8000×0.6 = 0.1 + 0.1875 = 0.2875；闸门严格小于，等号不成立。
        assertEquals(0.2875f, h.state.shadeWalk, 1e-3f)
        assertFalse(h.state.stuffy)
    }

    @Test
    fun `bays below three clamps to three and counts clamped`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(0))
        assertEquals(3, h.state.spec.bayCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingstoaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingstoaStage.Degraded, h.stage)
    }

    @Test
    fun `bays above forty clamps to forty`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(50))
        assertEquals(40, h.state.spec.bayCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `eave below two thousand clamps to two thousand`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(1000))
        assertEquals(2000, h.state.spec.eaveHeightMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingstoaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `eave above eight thousand clamps to eight thousand`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(9000))
        assertEquals(8000, h.state.spec.eaveHeightMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same bays and eave is idempotent`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(4000))
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(4000))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingstoaMark.IDEMPOTENT, h.lastMark)
        // 10/40×0.4 + 4000/8000×0.6 = 0.1 + 0.3 = 0.4。
        assertEquals(0.4f, h.state.shadeWalk, 1e-3f)
    }

    @Test
    fun `eave before bays is rejected and stays empty`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetEave(4000))
        assertEquals(ReadingstoaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingstoaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `minimum bounds keep low shade walk and flag stuffy`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(3))
        h.dispatch(ReadingstoaEvent.SetEave(2000))
        // 3/40×0.4 + 2000/8000×0.6 = 0.03 + 0.15 = 0.18；2000 < 2500 判闷热。
        assertEquals(0.18f, h.state.shadeWalk, 1e-3f)
        assertTrue(h.state.stuffy)
    }

    @Test
    fun `middle bounds reach mid shade walk without stuffiness`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(20))
        h.dispatch(ReadingstoaEvent.SetEave(5000))
        // 20/40×0.4 + 5000/8000×0.6 = 0.2 + 0.375 = 0.575。
        assertEquals(0.575f, h.state.shadeWalk, 1e-3f)
        assertFalse(h.state.stuffy)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(40))
        h.dispatch(ReadingstoaEvent.SetEave(8000))
        h.dispatch(ReadingstoaEvent.Reset)
        assertEquals(ReadingstoaStage.Empty, h.stage)
        assertEquals(0f, h.state.shadeWalk, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(0))
        h.dispatch(ReadingstoaEvent.SetBays(40))
        assertEquals(ReadingstoaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(0))
        h.dispatch(ReadingstoaEvent.SetEave(4000))
        h.dispatch(ReadingstoaEvent.SetEave(4000))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingstoaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设开间 + 设檐高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(10))
        h.dispatch(ReadingstoaEvent.SetEave(4000))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位开间 20、檐高未设取 2000，游走 = 20/40×0.4 + 2000/8000×0.6 = 0.2 + 0.15 = 0.35。
    @Test
    fun `bays only blends minimum eave part`() {
        val h = ReadingstoaHost()
        h.dispatch(ReadingstoaEvent.SetBays(20))
        assertEquals(0.35f, h.state.shadeWalk, 1e-4f)
    }
}
