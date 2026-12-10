package io.legado.app.core.host.inkchromeoxide12

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide12 铬层抖动状态机纯 JVM 单测。
 *
 * 判据回源 W631 §B：chrome [0,10]；sampleMilli = chrome * 1000；
 * deltaMilli = |sampleMilli - 上一样本|（首样本 0）；窗口最多 3 条 |delta|，
 * 满则挤最旧；scoreMilli = 窗口 |delta| 之和整除条数。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeJitterHostTest {

    // 空态：四个派生字段全 0，事件总数 0，键序与 Model 派生字段一致。
    @Test
    fun `ic12 empty state zeros and keys`() {
        val host = ChromeJitterHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "deltaMilli", "scoreMilli", "windowCount"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准第 1 步：chrome 10 → sample 10000，首样本 delta 0，窗口 1 条，score 0。
    @Test
    fun `ic12 baseline step one`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准第 2 步：chrome 4 → sample 4000，delta 6000，窗口 2 条，score 3000。
    @Test
    fun `ic12 baseline step two`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(4))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(6000, host.snapshot()["deltaMilli"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 基准第 3 步：chrome 7 → sample 7000，delta 3000，窗口 3 条，score 3000。
    @Test
    fun `ic12 baseline step three`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(4))
        host.dispatch(ChromeJitterEvent.Push(7))
        assertEquals(7000, host.snapshot()["sampleMilli"])
        assertEquals(3000, host.snapshot()["deltaMilli"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准第 4 步：chrome 1 → sample 1000，delta 6000，挤掉最旧 0，score 5000。
    @Test
    fun `ic12 baseline step four`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(4))
        host.dispatch(ChromeJitterEvent.Push(7))
        host.dispatch(ChromeJitterEvent.Push(1))
        assertEquals(1000, host.snapshot()["sampleMilli"])
        assertEquals(6000, host.snapshot()["deltaMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 首样本 delta 恒为 0：单推 chrome 5，sample 5000，delta 0，窗口 1 条。
    @Test
    fun `ic12 first sample delta zero`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 相邻两次等值：第二次 sample 不变，delta 0，窗口 2 条，score 0。
    @Test
    fun `ic12 adjacent equal delta zero`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(5))
        host.dispatch(ChromeJitterEvent.Push(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 窗口未满 1 条：单推时 score 等于窗口内唯一 |delta|（首样本为 0）。
    @Test
    fun `ic12 window single entry score equals delta`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        assertEquals(1, host.snapshot()["windowCount"])
        assertEquals(host.snapshot()["deltaMilli"], host.snapshot()["scoreMilli"])
    }

    // 窗口未满 2 条：10 → 0，delta 10000，score = (0+10000)/2 = 5000。
    @Test
    fun `ic12 window two entries average`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["deltaMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 满 3 条后挤掉最旧：0,10,5,7，末步窗口 [10000,5000,2000]，score 5666。
    @Test
    fun `ic12 full window evicts oldest`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(0))
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(5))
        host.dispatch(ChromeJitterEvent.Push(7))
        assertEquals(7000, host.snapshot()["sampleMilli"])
        assertEquals(2000, host.snapshot()["deltaMilli"])
        assertEquals(5666, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // Reset 清 prev 与窗口：三步后 Reset，再推 10 视同首样本，delta 0、窗口 1 条。
    @Test
    fun `ic12 reset clears prev and window`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(4))
        host.dispatch(ChromeJitterEvent.Push(7))
        host.dispatch(ChromeJitterEvent.Reset)
        host.dispatch(ChromeJitterEvent.Push(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // Reset 复原模型：置高后 Reset，回到全零初始态，窗口计数 0。
    @Test
    fun `ic12 reset restores empty model`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(4))
        host.dispatch(ChromeJitterEvent.Reset)
        assertEquals(ChromeJitterModel(), host.state())
        assertEquals(0, host.snapshot()["windowCount"])
    }

    // 钳制上界：200 钳到 10，样本按钳后值 10000，clampCount +1。
    @Test
    fun `ic12 clamp upper bound`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(200))
        assertEquals(10, host.state().chrome)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制下界：-3 钳到 0，样本 0，clampCount +1。
    @Test
    fun `ic12 clamp lower bound`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(-3))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制累计：连续两次越界各计一次，终态落在下界 0，样本按钳后值。
    @Test
    fun `ic12 clamp count accumulates and uses clamped value`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(200))
        host.dispatch(ChromeJitterEvent.Push(-200))
        assertEquals(2, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.snapshot()["sampleMilli"])
    }

    // 不变式：只推 Push 时，eventTotal == successCount。
    @Test
    fun `ic12 invariant event total equals success`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(4))
        host.dispatch(ChromeJitterEvent.Push(7))
        assertEquals(host.statsSnapshot()["eventTotal"], host.statsSnapshot()["successCount"])
    }

    // 快照键序：sampleMilli、deltaMilli、scoreMilli、windowCount。
    @Test
    fun `ic12 snapshot key order`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(1))
        assertEquals(
            listOf("sampleMilli", "deltaMilli", "scoreMilli", "windowCount"),
            host.snapshot().keys.toList(),
        )
    }

    // 连续多事件终态：10,1,5 → chrome 5，sample 5000，delta 4000，score 4333。
    @Test
    fun `ic12 multi event final state`() {
        val host = ChromeJitterHost()
        host.dispatch(ChromeJitterEvent.Push(10))
        host.dispatch(ChromeJitterEvent.Push(1))
        host.dispatch(ChromeJitterEvent.Push(5))
        assertEquals(5, host.state().chrome)
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(4000, host.snapshot()["deltaMilli"])
        assertEquals(4333, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }
}
