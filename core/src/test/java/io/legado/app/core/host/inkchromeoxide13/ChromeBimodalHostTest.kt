package io.legado.app.core.host.inkchromeoxide13

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide13 铬粉双峰状态机纯 JVM 单测。
 *
 * 判据回源 W632 §B：chrome [0,10]；sampleMilli = chrome * 1000；
 * sampleMilli < 5000 计 lowCount，否则计 highCount（等于 5000 算高）；
 * dominanceMilli = round(10000.0*max(low,high)/(low+high))，scoreMilli = dominanceMilli。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeBimodalHostTest {

    // 空态：两侧计数 0、优势度 0、样本 0，键序固定。
    @Test
    fun `io13 empty state zeros and keys`() {
        val host = ChromeBimodalHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(0, host.snapshot()["dominanceMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "lowCount", "highCount", "dominanceMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准第 1 步：chrome 10 → 样本 10000，落高侧，优势度 10000。
    @Test
    fun `io13 baseline step one chrome 10`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(1, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准第 2 步：chrome 5 → 样本 5000（等于分界算高），高侧 2，优势度 10000。
    @Test
    fun `io13 baseline step two chrome 5`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 基准第 3 步：chrome 4 → 样本 4000，低侧 1、高侧 2，优势度 6667。
    @Test
    fun `io13 baseline step three chrome 4`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Push(4))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(6667, host.snapshot()["dominanceMilli"])
    }

    // 基准第 4 步：chrome 1 → 样本 1000，两侧各 2，优势度 5000。
    @Test
    fun `io13 baseline step four chrome 1`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Push(4))
        host.dispatch(ChromeBimodalEvent.Push(1))
        assertEquals(1000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(5000, host.snapshot()["dominanceMilli"])
    }

    // 基准第 5 步：chrome 9 → 样本 9000，低 2 高 3，优势度 6000。
    @Test
    fun `io13 baseline step five chrome 9`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Push(4))
        host.dispatch(ChromeBimodalEvent.Push(1))
        host.dispatch(ChromeBimodalEvent.Push(9))
        assertEquals(9000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(3, host.snapshot()["highCount"])
        assertEquals(6000, host.snapshot()["dominanceMilli"])
    }

    // 全落高侧：10/5/9，高 3 低 0，优势度 10000。
    @Test
    fun `io13 all high side dominance ten thousand`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Push(9))
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(3, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 全落低侧：4/1/0，低 3 高 0，优势度 10000；样本依次 4000/1000/0。
    @Test
    fun `io13 all low side dominance ten thousand`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(4))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        host.dispatch(ChromeBimodalEvent.Push(1))
        assertEquals(1000, host.snapshot()["sampleMilli"])
        host.dispatch(ChromeBimodalEvent.Push(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 一侧反超过程：先高 2 再补 1 低，优势度由 10000 掉到 6667。
    @Test
    fun `io13 side reversal drops dominance to 6667`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        assertEquals(10000, host.snapshot()["dominanceMilli"])
        host.dispatch(ChromeBimodalEvent.Push(4))
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(6667, host.snapshot()["dominanceMilli"])
    }

    // 两边相等：4/1/5/9，低 2 高 2，优势度 5000。
    @Test
    fun `io13 equal sides dominance 5000`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(4))
        host.dispatch(ChromeBimodalEvent.Push(1))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Push(9))
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(5000, host.snapshot()["dominanceMilli"])
    }

    // Reset 复原：两侧计数清零，铬粉归 0，优势度回落 0。
    @Test
    fun `io13 reset clears both counts`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Reset)
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(0, host.snapshot()["dominanceMilli"])
        assertEquals(0, host.snapshot()["sampleMilli"])
    }

    // 空态 Reset：事件计入 eventTotal，计数与状态不动。
    @Test
    fun `io13 reset on empty`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Reset)
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["lowCount"])
        assertEquals(0, host.statsSnapshot()["highCount"])
    }

    // 钳制上界：20 钳到 10，clampCount +1，按钳后值算样本 10000。
    @Test
    fun `io13 clamp upper bound`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(20))
        assertEquals(10, host.state().chrome)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["highCount"])
    }

    // 钳制下界：-3 钳到 0，clampCount +1，按钳后值算样本 0。
    @Test
    fun `io13 clamp lower bound`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(-3))
        assertEquals(0, host.state().chrome)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["lowCount"])
    }

    // 钳后落侧：上界钳值算高、下界钳值算低，两侧各记一次。
    @Test
    fun `io13 clamp uses clamped value for sample`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(20))
        host.dispatch(ChromeBimodalEvent.Push(-3))
        assertEquals(1, host.snapshot()["highCount"])
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.statsSnapshot()["chromeClampCount"])
    }

    // 得分与优势度同值：基准五步后逐项相等。
    @Test
    fun `io13 score milli equals dominance`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(5))
        host.dispatch(ChromeBimodalEvent.Push(4))
        host.dispatch(ChromeBimodalEvent.Push(1))
        host.dispatch(ChromeBimodalEvent.Push(9))
        assertEquals(host.snapshot()["dominanceMilli"], host.snapshot()["scoreMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 快照键序与派生顺序一致，五个键逐一在册。
    @Test
    fun `io13 snapshot key order`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(4))
        assertEquals(
            listOf("sampleMilli", "lowCount", "highCount", "dominanceMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 不变式：仅 Push 序列下 eventTotal == lowCount + highCount。
    @Test
    fun `io13 event total equals side breakdown`() {
        val host = ChromeBimodalHost()
        host.dispatch(ChromeBimodalEvent.Push(10))
        host.dispatch(ChromeBimodalEvent.Push(4))
        host.dispatch(ChromeBimodalEvent.Push(9))
        val s = host.statsSnapshot()
        assertEquals(s["eventTotal"], s["lowCount"]!! + s["highCount"]!!)
    }
}
