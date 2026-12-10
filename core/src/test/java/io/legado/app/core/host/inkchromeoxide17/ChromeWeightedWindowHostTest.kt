package io.legado.app.core.host.inkchromeoxide17

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide17 铬面线性加权窗状态机纯 JVM 单测。
 *
 * 判据回源 W640 §B：chrome [0,10]，sampleMilli = chrome * 1000；
 * 窗口最多 4 条，权重最新→最旧 4、3、2、1，分母为实际权重和
 * （1 条 4，2 条 7，3 条 9，4 条 10），scoreMilli = 加权和整除分母。
 * 断言按快照字段全等比对，改坏即红。
 */
class ChromeWeightedWindowHostTest {

    // 空态：四项快照全 0，事件总数 0，键序与约定一致。
    @Test
    fun `ic17 empty state snapshot keys and zeros`() {
        val host = ChromeWeightedWindowHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["weightSum"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "scoreMilli", "weightSum", "windowCount"),
            host.snapshot().keys.toList(),
        )
    }

    // 单样本：权重 4，scoreMilli 即样本自身。
    @Test
    fun `ic17 single sample equals itself`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        assertEquals(2000, host.snapshot()["sampleMilli"])
        assertEquals(2000, host.snapshot()["scoreMilli"])
        assertEquals(4, host.snapshot()["weightSum"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 两样本：分母 7，4000*4 + 2000*3 = 22000，整除得 3142。
    @Test
    fun `ic17 two samples denominator seven`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        host.dispatch(ChromeWeightedWindowEvent.Sample(4))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(3142, host.snapshot()["scoreMilli"])
        assertEquals(7, host.snapshot()["weightSum"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 三样本：分母 9，6000*4 + 4000*3 + 2000*2 = 40000，整除得 4444。
    @Test
    fun `ic17 three samples denominator nine`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        host.dispatch(ChromeWeightedWindowEvent.Sample(4))
        host.dispatch(ChromeWeightedWindowEvent.Sample(6))
        assertEquals(6000, host.snapshot()["sampleMilli"])
        assertEquals(4444, host.snapshot()["scoreMilli"])
        assertEquals(9, host.snapshot()["weightSum"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 四样本：分母 10，8000*4 + 6000*3 + 4000*2 + 2000*1 = 60000，整除得 6000。
    @Test
    fun `ic17 four samples denominator ten`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        host.dispatch(ChromeWeightedWindowEvent.Sample(4))
        host.dispatch(ChromeWeightedWindowEvent.Sample(6))
        host.dispatch(ChromeWeightedWindowEvent.Sample(8))
        assertEquals(8000, host.snapshot()["sampleMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
        assertEquals(10, host.snapshot()["weightSum"])
        assertEquals(4, host.snapshot()["windowCount"])
    }

    // 第五条挤掉最旧：窗口仍 4 条，5000*4 + 8000*3 + 6000*2 + 4000*1 = 60000，得 6000。
    @Test
    fun `ic17 fifth sample evicts oldest keeps cap`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        host.dispatch(ChromeWeightedWindowEvent.Sample(4))
        host.dispatch(ChromeWeightedWindowEvent.Sample(6))
        host.dispatch(ChromeWeightedWindowEvent.Sample(8))
        host.dispatch(ChromeWeightedWindowEvent.Sample(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
        assertEquals(10, host.snapshot()["weightSum"])
        assertEquals(4, host.snapshot()["windowCount"])
    }

    // 权威基准全序列 [2,4,6,8,5] 逐拍回查。
    @Test
    fun `ic17 baseline full sequence tuple list`() {
        val host = ChromeWeightedWindowHost()
        val steps = listOf(2, 4, 6, 8, 5)
        val expected = listOf(
            Triple(2000, 2000, 4),
            Triple(4000, 3142, 7),
            Triple(6000, 4444, 9),
            Triple(8000, 6000, 10),
            Triple(5000, 6000, 10),
        )
        steps.forEachIndexed { index, chrome ->
            host.dispatch(ChromeWeightedWindowEvent.Sample(chrome))
            val snap = host.snapshot()
            assertEquals(expected[index].first, snap["sampleMilli"])
            assertEquals(expected[index].second, snap["scoreMilli"])
            assertEquals(expected[index].third, snap["weightSum"])
            // 依同件多数用例口径：窗口上限 4，第五条挤掉最旧后 windowCount 仍为 4。
            assertEquals(minOf(index + 1, 4), snap["windowCount"])
        }
        assertEquals(5, host.statsSnapshot()["eventTotal"])
        assertEquals(5, host.statsSnapshot()["successCount"])
    }

    // Reset 清空窗口：计数与快照全部归零。
    @Test
    fun `ic17 reset clears window`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        host.dispatch(ChromeWeightedWindowEvent.Sample(4))
        host.dispatch(ChromeWeightedWindowEvent.Reset)
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["weightSum"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(ChromeWeightedWindowModel(0, 0), host.state())
    }

    // 空态 Reset 算幂等，success 不加。
    @Test
    fun `ic17 reset on empty is idempotent`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：99 钳到 10，sampleMilli 10000，chromeClampCount +1。
    @Test
    fun `ic17 clamp upper bound`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(99))
        assertEquals(10, host.state().chrome)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制下界：-3 钳到 0，sampleMilli 0，chromeClampCount +1。
    @Test
    fun `ic17 clamp lower bound`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(-3))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 两次越界各计一次钳制。
    @Test
    fun `ic17 clamp count accumulates twice`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(200))
        host.dispatch(ChromeWeightedWindowEvent.Sample(-200))
        assertEquals(2, host.statsSnapshot()["chromeClampCount"])
    }

    // 零样本：chrome 0 折算 0，窗口仍占一条，权重 4。
    @Test
    fun `ic17 zero sample stays in window`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(4, host.snapshot()["weightSum"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 每条被接受的样本 successCount +1。
    @Test
    fun `ic17 success count per accepted sample`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(3))
        host.dispatch(ChromeWeightedWindowEvent.Sample(6))
        host.dispatch(ChromeWeightedWindowEvent.Sample(9))
        assertEquals(3, host.statsSnapshot()["successCount"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `ic17 invariant event total equals breakdown`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(2))
        host.dispatch(ChromeWeightedWindowEvent.Sample(4))
        host.dispatch(ChromeWeightedWindowEvent.Reset)
        host.dispatch(ChromeWeightedWindowEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 连续五条满值后落零：窗口仍 4 条，最旧被挤，score 6000。
    @Test
    fun `ic17 eviction keeps four after five samples`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(10))
        host.dispatch(ChromeWeightedWindowEvent.Sample(10))
        host.dispatch(ChromeWeightedWindowEvent.Sample(10))
        host.dispatch(ChromeWeightedWindowEvent.Sample(10))
        host.dispatch(ChromeWeightedWindowEvent.Sample(0))
        assertEquals(4, host.snapshot()["windowCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 新样本权重压顶：先 0 后 10，10000*4 + 0*3 = 40000，分母 7，得 5714。
    @Test
    fun `ic17 recent sample dominates weight`() {
        val host = ChromeWeightedWindowHost()
        host.dispatch(ChromeWeightedWindowEvent.Sample(0))
        host.dispatch(ChromeWeightedWindowEvent.Sample(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(5714, host.snapshot()["scoreMilli"])
        assertEquals(7, host.snapshot()["weightSum"])
    }

    // 空基线：companion Empty 与新宿主初态一致，state 为初始 Model。
    @Test
    fun `ic17 companion empty matches fresh host`() {
        assertEquals(ChromeWeightedWindowModel(), ChromeWeightedWindowHost.Empty.state())
        assertEquals(0, ChromeWeightedWindowHost.Empty.state().chrome)
        assertEquals(ChromeWeightedWindowModel(), ChromeWeightedWindowHost().state())
    }
}
