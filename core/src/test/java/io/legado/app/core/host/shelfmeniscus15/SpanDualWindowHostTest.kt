package io.legado.app.core.host.shelfmeniscus15

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfmeniscus15 快慢双窗状态机纯 JVM 单测。
 *
 * 判据回源 W637 §A：span [0,20]，sampleMilli = span*500；
 * 窗口至多 4 条挤最旧；fastMilli = 最近 2 条整除均值，slowMilli = 全部整除均值；
 * scoreMilli = clamp(5000 + fastMilli - slowMilli, 0, 10000)。
 * 断言按快照字段全等比对，改坏即红。
 */
class SpanDualWindowHostTest {

    // 空态：窗口 0，快慢与样本全 0，评分持平 5000，键序与快照声明一致。
    @Test
    fun `sdw15 empty state defaults and keys`() {
        val host = SpanDualWindowHost()
        val snap = host.snapshot()
        assertEquals(0, snap["sampleMilli"])
        assertEquals(0, snap["fastMilli"])
        assertEquals(0, snap["slowMilli"])
        assertEquals(0, snap["windowCount"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(
            listOf("sampleMilli", "fastMilli", "slowMilli", "windowCount", "scoreMilli"),
            snap.keys.toList(),
        )
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 单样本：快慢同为样本值，差分为持平 5000。
    @Test
    fun `sdw15 single sample fast equal slow score base`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        val snap = host.snapshot()
        assertEquals(5000, snap["sampleMilli"])
        assertEquals(5000, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, snap["windowCount"])
    }

    // 基准第 1 条：span 10 → 5000，单窗持平。
    @Test
    fun `sdw15 baseline step one`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        val snap = host.snapshot()
        assertEquals(5000, snap["sampleMilli"])
        assertEquals(5000, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, snap["windowCount"])
    }

    // 基准第 2 条：span 14 → 7000，两窗均值 6000，持平。
    @Test
    fun `sdw15 baseline step two`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        host.dispatch(SpanDualWindowEvent.Sample(14))
        val snap = host.snapshot()
        assertEquals(7000, snap["sampleMilli"])
        assertEquals(6000, snap["fastMilli"])
        assertEquals(6000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(2, snap["windowCount"])
    }

    // 基准第 3 条：span 20 → 10000，快窗 8500 高于慢窗 7333，上行 6167。
    @Test
    fun `sdw15 baseline step three upward`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        host.dispatch(SpanDualWindowEvent.Sample(14))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        val snap = host.snapshot()
        assertEquals(10000, snap["sampleMilli"])
        assertEquals(8500, snap["fastMilli"])
        assertEquals(7333, snap["slowMilli"])
        assertEquals(6167, snap["scoreMilli"])
        assertEquals(3, snap["windowCount"])
    }

    // 基准第 4 条：span 12 → 6000，满 4 条，快 8000 慢 7000，上行 6000。
    @Test
    fun `sdw15 baseline step four full window`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        host.dispatch(SpanDualWindowEvent.Sample(14))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(12))
        val snap = host.snapshot()
        assertEquals(6000, snap["sampleMilli"])
        assertEquals(8000, snap["fastMilli"])
        assertEquals(7000, snap["slowMilli"])
        assertEquals(6000, snap["scoreMilli"])
        assertEquals(4, snap["windowCount"])
    }

    // 基准第 5 条：span 18 → 9000，挤掉最旧 5000；快 7500 低于慢 8000，回落 4500。
    @Test
    fun `sdw15 baseline step five evict downward`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        host.dispatch(SpanDualWindowEvent.Sample(14))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(12))
        host.dispatch(SpanDualWindowEvent.Sample(18))
        val snap = host.snapshot()
        assertEquals(9000, snap["sampleMilli"])
        assertEquals(7500, snap["fastMilli"])
        assertEquals(8000, snap["slowMilli"])
        assertEquals(4500, snap["scoreMilli"])
        assertEquals(4, snap["windowCount"])
    }

    // 两样本相等：快慢均等于该值，持平 5000。
    @Test
    fun `sdw15 two equal samples score base`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(5))
        host.dispatch(SpanDualWindowEvent.Sample(5))
        val snap = host.snapshot()
        assertEquals(2500, snap["sampleMilli"])
        assertEquals(2500, snap["fastMilli"])
        assertEquals(2500, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
    }

    // 上限截断：低低高高 [0,0,20,20]，快 10000 慢 5000，评分触顶 10000。
    @Test
    fun `sdw15 upper extreme score ceiling`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(0))
        host.dispatch(SpanDualWindowEvent.Sample(0))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        val snap = host.snapshot()
        assertEquals(10000, snap["sampleMilli"])
        assertEquals(10000, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(10000, snap["scoreMilli"])
    }

    // 下限截断：高高低低 [20,20,0,0]，快 0 慢 5000，评分触底 0。
    @Test
    fun `sdw15 lower extreme score floor`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(0))
        host.dispatch(SpanDualWindowEvent.Sample(0))
        val snap = host.snapshot()
        assertEquals(0, snap["sampleMilli"])
        assertEquals(0, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(0, snap["scoreMilli"])
    }

    // 钳制上界：25 钳到 20，sampleMilli 按钳后值 10000，clampCount +1。
    @Test
    fun `sdw15 clamp upper input`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(25))
        assertEquals(20, host.state().span)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 钳制下界：-3 钳到 0，sampleMilli 0，clampCount +1。
    @Test
    fun `sdw15 clamp lower input`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(-3))
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 两次越界各计一次钳制，钳后值参与入窗。
    @Test
    fun `sdw15 two clamps counted separately`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(25))
        host.dispatch(SpanDualWindowEvent.Sample(-9))
        assertEquals(2, host.statsSnapshot()["spanClampCount"])
        assertEquals(2, host.statsSnapshot()["pushCount"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // Reset 清空窗口：满窗后复位，样本/快慢/条数全部归零。
    @Test
    fun `sdw15 reset clears window`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(12))
        host.dispatch(SpanDualWindowEvent.Reset)
        val snap = host.snapshot()
        assertEquals(0, snap["sampleMilli"])
        assertEquals(0, snap["fastMilli"])
        assertEquals(0, snap["slowMilli"])
        assertEquals(0, snap["windowCount"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["resetCount"])
    }

    // 复位后再推样本：窗口重新从单条开始，快慢相等持平。
    @Test
    fun `sdw15 reset then fresh sample restarts window`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Reset)
        host.dispatch(SpanDualWindowEvent.Sample(8))
        val snap = host.snapshot()
        assertEquals(4000, snap["sampleMilli"])
        assertEquals(4000, snap["fastMilli"])
        assertEquals(4000, snap["slowMilli"])
        assertEquals(1, snap["windowCount"])
        assertEquals(5000, snap["scoreMilli"])
    }

    // 不变式：eventTotal == pushCount + resetCount。
    @Test
    fun `sdw15 invariant event total equals breakdown`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        host.dispatch(SpanDualWindowEvent.Sample(14))
        host.dispatch(SpanDualWindowEvent.Reset)
        host.dispatch(SpanDualWindowEvent.Sample(20))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["pushCount"]!! + s["resetCount"]!!,
        )
        assertEquals(3, s["pushCount"])
        assertEquals(1, s["resetCount"])
    }

    // 窗口容量：推入第 5 条后条数仍为 4，最旧样本被挤出。
    @Test
    fun `sdw15 window capped at four after five pushes`() {
        val host = SpanDualWindowHost()
        host.dispatch(SpanDualWindowEvent.Sample(10))
        host.dispatch(SpanDualWindowEvent.Sample(14))
        host.dispatch(SpanDualWindowEvent.Sample(20))
        host.dispatch(SpanDualWindowEvent.Sample(12))
        host.dispatch(SpanDualWindowEvent.Sample(18))
        assertEquals(4, host.snapshot()["windowCount"])
        assertEquals(5, host.statsSnapshot()["pushCount"])
    }

    // 空基线 companion：Empty 与新宿主状态一致。
    @Test
    fun `sdw15 companion empty baseline`() {
        assertEquals(0, SpanDualWindowHost.Empty.snapshot()["windowCount"])
        assertEquals(5000, SpanDualWindowHost.Empty.snapshot()["scoreMilli"])
    }
}
