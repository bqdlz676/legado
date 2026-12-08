package io.legado.app.core.host.inkpalegreen15

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkpalegreen15 快慢双窗状态机纯 JVM 单测。
 *
 * 判据回源 W637 §B：chalk [0,9]，sampleMilli = chalk*1000；
 * 窗口至多 4 条挤最旧；fastMilli = 最近 2 条整除均值，slowMilli = 全部整除均值；
 * scoreMilli = clamp(5000 + fastMilli - slowMilli, 0, 10000)。
 * 断言按快照字段全等比对，改坏即红。
 */
class ChalkDualWindowHostTest {

    // 空态：窗口 0，快慢与样本全 0，评分持平 5000，键序与快照声明一致。
    @Test
    fun `cdw15 empty state defaults and keys`() {
        val host = ChalkDualWindowHost()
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
    fun `cdw15 single sample fast equal slow score base`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        val snap = host.snapshot()
        assertEquals(6000, snap["sampleMilli"])
        assertEquals(6000, snap["fastMilli"])
        assertEquals(6000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, snap["windowCount"])
    }

    // 基准第 1 条：chalk 4 → 4000，单窗持平。
    @Test
    fun `cdw15 baseline step one`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        val snap = host.snapshot()
        assertEquals(4000, snap["sampleMilli"])
        assertEquals(4000, snap["fastMilli"])
        assertEquals(4000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, snap["windowCount"])
    }

    // 基准第 2 条：chalk 6 → 6000，两窗均值 5000，持平。
    @Test
    fun `cdw15 baseline step two`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        val snap = host.snapshot()
        assertEquals(6000, snap["sampleMilli"])
        assertEquals(5000, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(2, snap["windowCount"])
    }

    // 基准第 3 条：chalk 9 → 9000，快窗 7500 高于慢窗 6333，上行 6167。
    @Test
    fun `cdw15 baseline step three upward`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        val snap = host.snapshot()
        assertEquals(9000, snap["sampleMilli"])
        assertEquals(7500, snap["fastMilli"])
        assertEquals(6333, snap["slowMilli"])
        assertEquals(6167, snap["scoreMilli"])
        assertEquals(3, snap["windowCount"])
    }

    // 基准第 4 条：chalk 5 → 5000，满 4 条，快 7000 慢 6000，上行 6000。
    @Test
    fun `cdw15 baseline step four full window`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(5))
        val snap = host.snapshot()
        assertEquals(5000, snap["sampleMilli"])
        assertEquals(7000, snap["fastMilli"])
        assertEquals(6000, snap["slowMilli"])
        assertEquals(6000, snap["scoreMilli"])
        assertEquals(4, snap["windowCount"])
    }

    // 基准第 5 条：chalk 8 → 8000，挤掉最旧 4000；快 6500 低于慢 7000，回落 4500。
    @Test
    fun `cdw15 baseline step five evict downward`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(5))
        host.dispatch(ChalkDualWindowEvent.Sample(8))
        val snap = host.snapshot()
        assertEquals(8000, snap["sampleMilli"])
        assertEquals(6500, snap["fastMilli"])
        assertEquals(7000, snap["slowMilli"])
        assertEquals(4500, snap["scoreMilli"])
        assertEquals(4, snap["windowCount"])
    }

    // 两样本相等：快慢均等于该值，持平 5000。
    @Test
    fun `cdw15 two equal samples score base`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        val snap = host.snapshot()
        assertEquals(4000, snap["sampleMilli"])
        assertEquals(4000, snap["fastMilli"])
        assertEquals(4000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
    }

    // 域内上沿：低低高高 [0,0,9,9]，快 9000 慢 4500，评分 9500（域内未触顶 10000）。
    @Test
    fun `cdw15 upper reachable score near ceiling`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(0))
        host.dispatch(ChalkDualWindowEvent.Sample(0))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        val snap = host.snapshot()
        assertEquals(9000, snap["sampleMilli"])
        assertEquals(9000, snap["fastMilli"])
        assertEquals(4500, snap["slowMilli"])
        assertEquals(9500, snap["scoreMilli"])
    }

    // 域内下沿：高高低低 [9,9,0,0]，快 0 慢 4500，评分 500（域内未触底 0）。
    @Test
    fun `cdw15 lower reachable score near floor`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(0))
        host.dispatch(ChalkDualWindowEvent.Sample(0))
        val snap = host.snapshot()
        assertEquals(0, snap["sampleMilli"])
        assertEquals(0, snap["fastMilli"])
        assertEquals(4500, snap["slowMilli"])
        assertEquals(500, snap["scoreMilli"])
    }

    // 钳制上界：12 钳到 9，sampleMilli 按钳后值 9000，clampCount +1。
    @Test
    fun `cdw15 clamp upper input`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(12))
        assertEquals(9, host.state().chalk)
        assertEquals(9000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 钳制下界：-2 钳到 0，sampleMilli 0，clampCount +1。
    @Test
    fun `cdw15 clamp lower input`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(-2))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 两次越界各计一次钳制，钳后值参与入窗。
    @Test
    fun `cdw15 two clamps counted separately`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(12))
        host.dispatch(ChalkDualWindowEvent.Sample(-7))
        assertEquals(2, host.statsSnapshot()["chalkClampCount"])
        assertEquals(2, host.statsSnapshot()["pushCount"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // Reset 清空窗口：满窗后复位，样本/快慢/条数全部归零。
    @Test
    fun `cdw15 reset clears window`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(5))
        host.dispatch(ChalkDualWindowEvent.Reset)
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
    fun `cdw15 reset then fresh sample restarts window`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Reset)
        host.dispatch(ChalkDualWindowEvent.Sample(3))
        val snap = host.snapshot()
        assertEquals(3000, snap["sampleMilli"])
        assertEquals(3000, snap["fastMilli"])
        assertEquals(3000, snap["slowMilli"])
        assertEquals(1, snap["windowCount"])
        assertEquals(5000, snap["scoreMilli"])
    }

    // 不变式：eventTotal == pushCount + resetCount。
    @Test
    fun `cdw15 invariant event total equals breakdown`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        host.dispatch(ChalkDualWindowEvent.Reset)
        host.dispatch(ChalkDualWindowEvent.Sample(9))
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
    fun `cdw15 window capped at four after five pushes`() {
        val host = ChalkDualWindowHost()
        host.dispatch(ChalkDualWindowEvent.Sample(4))
        host.dispatch(ChalkDualWindowEvent.Sample(6))
        host.dispatch(ChalkDualWindowEvent.Sample(9))
        host.dispatch(ChalkDualWindowEvent.Sample(5))
        host.dispatch(ChalkDualWindowEvent.Sample(8))
        assertEquals(4, host.snapshot()["windowCount"])
        assertEquals(5, host.statsSnapshot()["pushCount"])
    }

    // 空基线 companion：Empty 与新宿主状态一致。
    @Test
    fun `cdw15 companion empty baseline`() {
        assertEquals(0, ChalkDualWindowHost.Empty.snapshot()["windowCount"])
        assertEquals(5000, ChalkDualWindowHost.Empty.snapshot()["scoreMilli"])
    }
}
