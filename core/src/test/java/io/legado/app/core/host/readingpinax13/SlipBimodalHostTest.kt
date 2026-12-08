package io.legado.app.core.host.readingpinax13

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax13 签牌双峰状态机纯 JVM 单测。
 *
 * 判据回源 W632 §C：slips [0,36]；sampleMilli = round(10000.0*slips/36.0)；
 * sampleMilli < 5000 计 lowCount，否则计 highCount（等于 5000 算高）；
 * dominanceMilli = round(10000.0*max(low,high)/(low+high))，scoreMilli = dominanceMilli。
 * 断言按字段全等比对，改坏即红。
 */
class SlipBimodalHostTest {

    // 空态：两侧计数 0、优势度 0、样本 0，键序固定。
    @Test
    fun `rp13 empty state zeros and keys`() {
        val host = SlipBimodalHost()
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

    // 基准第 1 步：slips 36 → 样本 10000，落高侧，优势度 10000。
    @Test
    fun `rp13 baseline step one slips 36`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(1, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准第 2 步：slips 18 → 样本 5000（等于分界算高），高侧 2，优势度 10000。
    @Test
    fun `rp13 baseline step two slips 18`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 基准第 3 步：slips 12 → 样本 3333，低侧 1、高侧 2，优势度 6667。
    @Test
    fun `rp13 baseline step three slips 12`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Push(12))
        assertEquals(3333, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(6667, host.snapshot()["dominanceMilli"])
    }

    // 基准第 4 步：slips 4 → 样本 1111，两侧各 2，优势度 5000。
    @Test
    fun `rp13 baseline step four slips 4`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Push(12))
        host.dispatch(SlipBimodalEvent.Push(4))
        assertEquals(1111, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(5000, host.snapshot()["dominanceMilli"])
    }

    // 基准第 5 步：slips 27 → 样本 7500，低 2 高 3，优势度 6000。
    @Test
    fun `rp13 baseline step five slips 27`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Push(12))
        host.dispatch(SlipBimodalEvent.Push(4))
        host.dispatch(SlipBimodalEvent.Push(27))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(3, host.snapshot()["highCount"])
        assertEquals(6000, host.snapshot()["dominanceMilli"])
    }

    // 全落高侧：36/18/27，高 3 低 0，优势度 10000。
    @Test
    fun `rp13 all high side dominance ten thousand`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Push(27))
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(3, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 全落低侧：12/4/17，低 3 高 0，优势度 10000；样本依次 3333/1111/4722。
    @Test
    fun `rp13 all low side dominance ten thousand`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(12))
        assertEquals(3333, host.snapshot()["sampleMilli"])
        host.dispatch(SlipBimodalEvent.Push(4))
        assertEquals(1111, host.snapshot()["sampleMilli"])
        host.dispatch(SlipBimodalEvent.Push(17))
        assertEquals(4722, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 一侧反超过程：先高 2 再补 1 低，优势度由 10000 掉到 6667。
    @Test
    fun `rp13 side reversal drops dominance to 6667`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        assertEquals(10000, host.snapshot()["dominanceMilli"])
        host.dispatch(SlipBimodalEvent.Push(12))
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(6667, host.snapshot()["dominanceMilli"])
    }

    // 两边相等：12/4/18/27，低 2 高 2，优势度 5000。
    @Test
    fun `rp13 equal sides dominance 5000`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(12))
        host.dispatch(SlipBimodalEvent.Push(4))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Push(27))
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(5000, host.snapshot()["dominanceMilli"])
    }

    // Reset 复原：两侧计数清零，签牌归 0，优势度回落 0。
    @Test
    fun `rp13 reset clears both counts`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Reset)
        assertEquals(0, host.state().slips)
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(0, host.snapshot()["dominanceMilli"])
        assertEquals(0, host.snapshot()["sampleMilli"])
    }

    // 空态 Reset：事件计入 eventTotal，计数与状态不动。
    @Test
    fun `rp13 reset on empty`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Reset)
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["lowCount"])
        assertEquals(0, host.statsSnapshot()["highCount"])
    }

    // 钳制上界：100 钳到 36，clampCount +1，按钳后值算样本 10000。
    @Test
    fun `rp13 clamp upper bound`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(100))
        assertEquals(36, host.state().slips)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["highCount"])
    }

    // 钳制下界：-7 钳到 0，clampCount +1，按钳后值算样本 0。
    @Test
    fun `rp13 clamp lower bound`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(-7))
        assertEquals(0, host.state().slips)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["lowCount"])
    }

    // 钳后落侧：上界钳值算高、下界钳值算低，两侧各记一次。
    @Test
    fun `rp13 clamp uses clamped value for sample`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(100))
        host.dispatch(SlipBimodalEvent.Push(-7))
        assertEquals(1, host.snapshot()["highCount"])
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.statsSnapshot()["slipsClampCount"])
    }

    // 得分与优势度同值：基准五步后逐项相等。
    @Test
    fun `rp13 score milli equals dominance`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(18))
        host.dispatch(SlipBimodalEvent.Push(12))
        host.dispatch(SlipBimodalEvent.Push(4))
        host.dispatch(SlipBimodalEvent.Push(27))
        assertEquals(host.snapshot()["dominanceMilli"], host.snapshot()["scoreMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 快照键序与派生顺序一致，五个键逐一在册。
    @Test
    fun `rp13 snapshot key order`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(12))
        assertEquals(
            listOf("sampleMilli", "lowCount", "highCount", "dominanceMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 不变式：仅 Push 序列下 eventTotal == lowCount + highCount。
    @Test
    fun `rp13 event total equals side breakdown`() {
        val host = SlipBimodalHost()
        host.dispatch(SlipBimodalEvent.Push(36))
        host.dispatch(SlipBimodalEvent.Push(12))
        host.dispatch(SlipBimodalEvent.Push(27))
        val s = host.statsSnapshot()
        assertEquals(s["eventTotal"], s["lowCount"]!! + s["highCount"]!!)
    }
}
