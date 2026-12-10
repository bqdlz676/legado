package io.legado.app.core.host.shelfabacus21

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus21 轨距线性加权窗状态机纯 JVM 单测。
 *
 * 判据回源 W640 §A：rail [0,20]，sampleMilli = rail * 500；
 * 窗口最多 4 条，权重最新→最旧 4、3、2、1，分母为实际权重和
 * （1 条 4，2 条 7，3 条 9，4 条 10），scoreMilli = 加权和整除分母。
 * 断言按快照字段全等比对，改坏即红。
 */
class RailWeightedWindowHostTest {

    // 空态：四项快照全 0，事件总数 0，键序与约定一致。
    @Test
    fun `ab21 empty state snapshot keys and zeros`() {
        val host = RailWeightedWindowHost()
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
    fun `ab21 single sample equals itself`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
        assertEquals(4, host.snapshot()["weightSum"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 两样本：分母 7，6000*4 + 4000*3 = 36000，整除得 5142。
    @Test
    fun `ab21 two samples denominator seven`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        host.dispatch(RailWeightedWindowEvent.Sample(12))
        assertEquals(6000, host.snapshot()["sampleMilli"])
        assertEquals(5142, host.snapshot()["scoreMilli"])
        assertEquals(7, host.snapshot()["weightSum"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 三样本：分母 9，8000*4 + 6000*3 + 4000*2 = 58000，整除得 6444。
    @Test
    fun `ab21 three samples denominator nine`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        host.dispatch(RailWeightedWindowEvent.Sample(12))
        host.dispatch(RailWeightedWindowEvent.Sample(16))
        assertEquals(8000, host.snapshot()["sampleMilli"])
        assertEquals(6444, host.snapshot()["scoreMilli"])
        assertEquals(9, host.snapshot()["weightSum"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 四样本：分母 10，10000*4 + 8000*3 + 6000*2 + 4000*1 = 80000，整除得 8000。
    @Test
    fun `ab21 four samples denominator ten`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        host.dispatch(RailWeightedWindowEvent.Sample(12))
        host.dispatch(RailWeightedWindowEvent.Sample(16))
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        assertEquals(10, host.snapshot()["weightSum"])
        assertEquals(4, host.snapshot()["windowCount"])
    }

    // 第五条挤掉最旧：窗口仍 4 条，5000*4 + 10000*3 + 8000*2 + 6000*1 = 72000，得 7200。
    @Test
    fun `ab21 fifth sample evicts oldest keeps cap`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        host.dispatch(RailWeightedWindowEvent.Sample(12))
        host.dispatch(RailWeightedWindowEvent.Sample(16))
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        host.dispatch(RailWeightedWindowEvent.Sample(10))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(7200, host.snapshot()["scoreMilli"])
        assertEquals(10, host.snapshot()["weightSum"])
        assertEquals(4, host.snapshot()["windowCount"])
    }

    // 权威基准全序列 [8,12,16,20,10] 逐拍回查。
    @Test
    fun `ab21 baseline full sequence tuple list`() {
        val host = RailWeightedWindowHost()
        val steps = listOf(8, 12, 16, 20, 10)
        val expected = listOf(
            Triple(4000, 4000, 4),
            Triple(6000, 5142, 7),
            Triple(8000, 6444, 9),
            Triple(10000, 8000, 10),
            Triple(5000, 7200, 10),
        )
        steps.forEachIndexed { index, rail ->
            host.dispatch(RailWeightedWindowEvent.Sample(rail))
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
    fun `ab21 reset clears window`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        host.dispatch(RailWeightedWindowEvent.Sample(12))
        host.dispatch(RailWeightedWindowEvent.Reset)
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["weightSum"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(RailWeightedWindowModel(0, 0), host.state())
    }

    // 空态 Reset 算幂等，success 不加。
    @Test
    fun `ab21 reset on empty is idempotent`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：100 钳到 20，sampleMilli 10000，railClampCount +1。
    @Test
    fun `ab21 clamp upper bound`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(100))
        assertEquals(20, host.state().rail)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["railClampCount"])
    }

    // 钳制下界：-5 钳到 0，sampleMilli 0，railClampCount +1。
    @Test
    fun `ab21 clamp lower bound`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(-5))
        assertEquals(0, host.state().rail)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["railClampCount"])
    }

    // 两次越界各计一次钳制。
    @Test
    fun `ab21 clamp count accumulates twice`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(200))
        host.dispatch(RailWeightedWindowEvent.Sample(-200))
        assertEquals(2, host.statsSnapshot()["railClampCount"])
    }

    // 零样本：rail 0 折算 0，窗口仍占一条，权重 4。
    @Test
    fun `ab21 zero sample stays in window`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(4, host.snapshot()["weightSum"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 每条被接受的样本 successCount +1。
    @Test
    fun `ab21 success count per accepted sample`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(5))
        host.dispatch(RailWeightedWindowEvent.Sample(10))
        host.dispatch(RailWeightedWindowEvent.Sample(15))
        assertEquals(3, host.statsSnapshot()["successCount"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `ab21 invariant event total equals breakdown`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(8))
        host.dispatch(RailWeightedWindowEvent.Sample(12))
        host.dispatch(RailWeightedWindowEvent.Reset)
        host.dispatch(RailWeightedWindowEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 连续五条满值后落零：窗口仍 4 条，最旧被挤，score 6000。
    @Test
    fun `ab21 eviction keeps four after five samples`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        host.dispatch(RailWeightedWindowEvent.Sample(0))
        assertEquals(4, host.snapshot()["windowCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 新样本权重压顶：先 0 后 20，10000*4 + 0*3 = 40000，分母 7，得 5714。
    @Test
    fun `ab21 recent sample dominates weight`() {
        val host = RailWeightedWindowHost()
        host.dispatch(RailWeightedWindowEvent.Sample(0))
        host.dispatch(RailWeightedWindowEvent.Sample(20))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(5714, host.snapshot()["scoreMilli"])
        assertEquals(7, host.snapshot()["weightSum"])
    }

    // 空基线：companion Empty 与新宿主初态一致，state 为初始 Model。
    @Test
    fun `ab21 companion empty matches fresh host`() {
        assertEquals(RailWeightedWindowModel(), RailWeightedWindowHost.Empty.state())
        assertEquals(0, RailWeightedWindowHost.Empty.state().rail)
        assertEquals(RailWeightedWindowModel(), RailWeightedWindowHost().state())
    }
}
