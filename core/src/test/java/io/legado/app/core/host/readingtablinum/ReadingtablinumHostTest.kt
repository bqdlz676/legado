package io.legado.app.core.host.readingtablinum

import io.legado.app.core.host.readingtablinum.ReadingtablinumEvent
import io.legado.app.core.host.readingtablinum.ReadingtablinumHost
import io.legado.app.core.host.readingtablinum.ReadingtablinumMark
import io.legado.app.core.host.readingtablinum.ReadingtablinumStage
import io.legado.app.core.host.readingtablinum.ReadingtablinumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读档案书房状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingtablinumHostTest {

    @Test
    fun `fresh host starts empty with zero reach and no crowd`() {
        val h = ReadingtablinumHost()
        assertEquals(ReadingtablinumStage.Empty, h.stage)
        assertEquals(0f, h.state.reach, 1e-4f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `set tiers seeds condition and leaves host non empty`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        assertTrue(h.stage != ReadingtablinumStage.Empty)
        assertEquals(3, h.state.spec.shelfTiers)
    }

    @Test
    fun `moderate tiers and scrolls land ready without crowd`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(1))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        // (6-1)/5×0.4 + 200/400×0.6 = 0.4 + 0.3 = 0.7，卷轴 200 不拥挤。
        assertEquals(0.7f, h.state.reach, 1e-4f)
        assertFalse(h.state.crowded)
        assertEquals(ReadingtablinumStage.Ready, h.stage)
    }

    @Test
    fun `reach blends tiers and scroll parts`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(6))
        h.dispatch(ReadingtablinumEvent.SetScrolls(400))
        // (6-6)/5×0.4 + 400/400×0.6 = 0 + 0.6 = 0.6。
        assertEquals(0.6f, h.state.reach, 1e-4f)
    }

    @Test
    fun `tiers below one clamps to one and counts clamped`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(0))
        assertEquals(1, h.state.spec.shelfTiers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingtablinumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingtablinumStage.Degraded, h.stage)
    }

    @Test
    fun `tiers above six clamps to six`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(9))
        assertEquals(6, h.state.spec.shelfTiers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scrolls below ten clamps to ten`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(5))
        assertEquals(10, h.state.spec.scrollCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scrolls above four hundred clamps to four hundred`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(500))
        assertEquals(400, h.state.spec.scrollCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scrolls over three hundred are flagged crowded`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(301))
        assertTrue(h.state.crowded)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(ReadingtablinumMark.CROWDED, h.lastMark)
        assertEquals(ReadingtablinumStage.Degraded, h.stage)
    }

    @Test
    fun `scrolls exactly three hundred are not crowded`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(300))
        assertFalse(h.state.crowded)
        assertEquals(0, h.stats.crowdedCount)
    }

    @Test
    fun `repeating same tiers and scrolls is idempotent`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(1))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        h.dispatch(ReadingtablinumEvent.SetTiers(1))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingtablinumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.7f, h.state.reach, 1e-4f)
    }

    @Test
    fun `scrolls before tiers is rejected and stays empty`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        assertEquals(ReadingtablinumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingtablinumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        h.dispatch(ReadingtablinumEvent.Reset)
        assertEquals(ReadingtablinumStage.Empty, h.stage)
        assertEquals(0f, h.state.reach, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(9))
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        assertEquals(ReadingtablinumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(9))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingtablinumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设层数 + 设卷轴两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(200))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位层 3、卷轴未设取 10，可达 = (6−3)/5×0.4 + 10/400×0.6 = 0.24 + 0.015 = 0.255；卷轴未越 300 不判拥挤。
    @Test
    fun `tiers only blends minimum scroll part`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        assertEquals(0.255f, h.state.reach, 1e-4f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `second tiers dispatch does not double count crowded`() {
        val h = ReadingtablinumHost()
        h.dispatch(ReadingtablinumEvent.SetTiers(3))
        h.dispatch(ReadingtablinumEvent.SetScrolls(301))
        assertEquals(1, h.stats.crowdedCount)
        h.dispatch(ReadingtablinumEvent.SetTiers(2))
        assertEquals(1, h.stats.crowdedCount)
    }
}
