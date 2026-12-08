package io.legado.app.core.host.readingchartarium15

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingchartarium15 快慢双窗状态机纯 JVM 单测。
 *
 * 判据回源 W637 §C：sheets [0,40]，sampleMilli = sheets*250；
 * 窗口至多 4 条挤最旧；fastMilli = 最近 2 条整除均值，slowMilli = 全部整除均值；
 * scoreMilli = clamp(5000 + fastMilli - slowMilli, 0, 10000)。
 * 断言按快照字段全等比对，改坏即红。
 */
class SheetDualWindowHostTest {

    // 空态：窗口 0，快慢与样本全 0，评分持平 5000，键序与快照声明一致。
    @Test
    fun `shdw15 empty state defaults and keys`() {
        val host = SheetDualWindowHost()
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
    fun `shdw15 single sample fast equal slow score base`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(20))
        val snap = host.snapshot()
        assertEquals(5000, snap["sampleMilli"])
        assertEquals(5000, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, snap["windowCount"])
    }

    // 基准第 1 条：sheets 12 → 3000，单窗持平。
    @Test
    fun `shdw15 baseline step one`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        val snap = host.snapshot()
        assertEquals(3000, snap["sampleMilli"])
        assertEquals(3000, snap["fastMilli"])
        assertEquals(3000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(1, snap["windowCount"])
    }

    // 基准第 2 条：sheets 20 → 5000，两窗均值 4000，持平。
    @Test
    fun `shdw15 baseline step two`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        host.dispatch(SheetDualWindowEvent.Sample(20))
        val snap = host.snapshot()
        assertEquals(5000, snap["sampleMilli"])
        assertEquals(4000, snap["fastMilli"])
        assertEquals(4000, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
        assertEquals(2, snap["windowCount"])
    }

    // 基准第 3 条：sheets 30 → 7500，快窗 6250 高于慢窗 5166，上行 6084。
    @Test
    fun `shdw15 baseline step three upward`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        host.dispatch(SheetDualWindowEvent.Sample(20))
        host.dispatch(SheetDualWindowEvent.Sample(30))
        val snap = host.snapshot()
        assertEquals(7500, snap["sampleMilli"])
        assertEquals(6250, snap["fastMilli"])
        assertEquals(5166, snap["slowMilli"])
        assertEquals(6084, snap["scoreMilli"])
        assertEquals(3, snap["windowCount"])
    }

    // 基准第 4 条：sheets 16 → 4000，满 4 条，快 5750 慢 4875，上行 5875。
    @Test
    fun `shdw15 baseline step four full window`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        host.dispatch(SheetDualWindowEvent.Sample(20))
        host.dispatch(SheetDualWindowEvent.Sample(30))
        host.dispatch(SheetDualWindowEvent.Sample(16))
        val snap = host.snapshot()
        assertEquals(4000, snap["sampleMilli"])
        assertEquals(5750, snap["fastMilli"])
        assertEquals(4875, snap["slowMilli"])
        assertEquals(5875, snap["scoreMilli"])
        assertEquals(4, snap["windowCount"])
    }

    // 基准第 5 条：sheets 26 → 6500，挤掉最旧 3000；快 5250 低于慢 5750，回落 4500。
    @Test
    fun `shdw15 baseline step five evict downward`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        host.dispatch(SheetDualWindowEvent.Sample(20))
        host.dispatch(SheetDualWindowEvent.Sample(30))
        host.dispatch(SheetDualWindowEvent.Sample(16))
        host.dispatch(SheetDualWindowEvent.Sample(26))
        val snap = host.snapshot()
        assertEquals(6500, snap["sampleMilli"])
        assertEquals(5250, snap["fastMilli"])
        assertEquals(5750, snap["slowMilli"])
        assertEquals(4500, snap["scoreMilli"])
        assertEquals(4, snap["windowCount"])
    }

    // 两样本相等：快慢均等于该值，持平 5000。
    @Test
    fun `shdw15 two equal samples score base`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(10))
        host.dispatch(SheetDualWindowEvent.Sample(10))
        val snap = host.snapshot()
        assertEquals(2500, snap["sampleMilli"])
        assertEquals(2500, snap["fastMilli"])
        assertEquals(2500, snap["slowMilli"])
        assertEquals(5000, snap["scoreMilli"])
    }

    // 上限截断：低低高高 [0,0,40,40]，快 10000 慢 5000，评分触顶 10000。
    @Test
    fun `shdw15 upper extreme score ceiling`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(0))
        host.dispatch(SheetDualWindowEvent.Sample(0))
        host.dispatch(SheetDualWindowEvent.Sample(40))
        host.dispatch(SheetDualWindowEvent.Sample(40))
        val snap = host.snapshot()
        assertEquals(10000, snap["sampleMilli"])
        assertEquals(10000, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(10000, snap["scoreMilli"])
    }

    // 下限截断：高高低低 [40,40,0,0]，快 0 慢 5000，评分触底 0。
    @Test
    fun `shdw15 lower extreme score floor`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(40))
        host.dispatch(SheetDualWindowEvent.Sample(40))
        host.dispatch(SheetDualWindowEvent.Sample(0))
        host.dispatch(SheetDualWindowEvent.Sample(0))
        val snap = host.snapshot()
        assertEquals(0, snap["sampleMilli"])
        assertEquals(0, snap["fastMilli"])
        assertEquals(5000, snap["slowMilli"])
        assertEquals(0, snap["scoreMilli"])
    }

    // 钳制上界：50 钳到 40，sampleMilli 按钳后值 10000，clampCount +1。
    @Test
    fun `shdw15 clamp upper input`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(50))
        assertEquals(40, host.state().sheets)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 钳制下界：-7 钳到 0，sampleMilli 0，clampCount +1。
    @Test
    fun `shdw15 clamp lower input`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(-7))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 两次越界各计一次钳制，钳后值参与入窗。
    @Test
    fun `shdw15 two clamps counted separately`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(50))
        host.dispatch(SheetDualWindowEvent.Sample(-9))
        assertEquals(2, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(2, host.statsSnapshot()["pushCount"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // Reset 清空窗口：满窗后复位，样本/快慢/条数全部归零。
    @Test
    fun `shdw15 reset clears window`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(40))
        host.dispatch(SheetDualWindowEvent.Sample(16))
        host.dispatch(SheetDualWindowEvent.Reset)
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
    fun `shdw15 reset then fresh sample restarts window`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(40))
        host.dispatch(SheetDualWindowEvent.Reset)
        host.dispatch(SheetDualWindowEvent.Sample(8))
        val snap = host.snapshot()
        assertEquals(2000, snap["sampleMilli"])
        assertEquals(2000, snap["fastMilli"])
        assertEquals(2000, snap["slowMilli"])
        assertEquals(1, snap["windowCount"])
        assertEquals(5000, snap["scoreMilli"])
    }

    // 不变式：eventTotal == pushCount + resetCount。
    @Test
    fun `shdw15 invariant event total equals breakdown`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        host.dispatch(SheetDualWindowEvent.Sample(20))
        host.dispatch(SheetDualWindowEvent.Reset)
        host.dispatch(SheetDualWindowEvent.Sample(30))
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
    fun `shdw15 window capped at four after five pushes`() {
        val host = SheetDualWindowHost()
        host.dispatch(SheetDualWindowEvent.Sample(12))
        host.dispatch(SheetDualWindowEvent.Sample(20))
        host.dispatch(SheetDualWindowEvent.Sample(30))
        host.dispatch(SheetDualWindowEvent.Sample(16))
        host.dispatch(SheetDualWindowEvent.Sample(26))
        assertEquals(4, host.snapshot()["windowCount"])
        assertEquals(5, host.statsSnapshot()["pushCount"])
    }

    // 空基线 companion：Empty 与新宿主状态一致。
    @Test
    fun `shdw15 companion empty baseline`() {
        assertEquals(0, SheetDualWindowHost.Empty.snapshot()["windowCount"])
        assertEquals(5000, SheetDualWindowHost.Empty.snapshot()["scoreMilli"])
    }
}
