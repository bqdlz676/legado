package io.legado.app.core.host.shelfabacus17

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus17 算珠双峰状态机纯 JVM 单测。
 *
 * 判据回源 W632 §A：bead [0,24]；sampleMilli = round(10000.0*bead/24.0)；
 * sampleMilli < 5000 计 lowCount，否则计 highCount（等于 5000 算高）；
 * dominanceMilli = round(10000.0*max(low,high)/(low+high))，scoreMilli = dominanceMilli。
 * 断言按字段全等比对，改坏即红。
 */
class BeadBimodalHostTest {

    // 空态：两侧计数 0、优势度 0、样本 0，键序固定。
    @Test
    fun `ab17 empty state zeros and keys`() {
        val host = BeadBimodalHost()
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

    // 基准第 1 步：bead 24 → 样本 10000，落高侧，优势度 10000。
    @Test
    fun `ab17 baseline step one bead 24`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(1, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准第 2 步：bead 12 → 样本 5000（等于分界算高），高侧 2，优势度 10000。
    @Test
    fun `ab17 baseline step two bead 12`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 基准第 3 步：bead 6 → 样本 2500，低侧 1、高侧 2，反超未成，优势度 6667。
    @Test
    fun `ab17 baseline step three bead 6`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Push(6))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(6667, host.snapshot()["dominanceMilli"])
    }

    // 基准第 4 步：bead 0 → 样本 0，两侧各 2，优势度 5000。
    @Test
    fun `ab17 baseline step four bead 0`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Push(6))
        host.dispatch(BeadBimodalEvent.Push(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(5000, host.snapshot()["dominanceMilli"])
    }

    // 基准第 5 步：bead 18 → 样本 7500，低 2 高 3，优势度 6000。
    @Test
    fun `ab17 baseline step five bead 18`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Push(6))
        host.dispatch(BeadBimodalEvent.Push(0))
        host.dispatch(BeadBimodalEvent.Push(18))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(3, host.snapshot()["highCount"])
        assertEquals(6000, host.snapshot()["dominanceMilli"])
    }

    // 全落高侧：24/12/18，高 3 低 0，优势度 10000。
    @Test
    fun `ab17 all high side dominance ten thousand`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Push(18))
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(3, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 全落低侧：6/0/11，低 3 高 0，优势度 10000；样本依次 2500/0/4583。
    @Test
    fun `ab17 all low side dominance ten thousand`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(6))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        host.dispatch(BeadBimodalEvent.Push(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        host.dispatch(BeadBimodalEvent.Push(11))
        assertEquals(4583, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(10000, host.snapshot()["dominanceMilli"])
    }

    // 一侧反超过程：先高 2 再补 1 低，优势度由 10000 掉到 6667。
    @Test
    fun `ab17 side reversal drops dominance to 6667`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        assertEquals(10000, host.snapshot()["dominanceMilli"])
        host.dispatch(BeadBimodalEvent.Push(6))
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(6667, host.snapshot()["dominanceMilli"])
    }

    // 两边相等：6/0/12/18，低 2 高 2，优势度 5000。
    @Test
    fun `ab17 equal sides dominance 5000`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(6))
        host.dispatch(BeadBimodalEvent.Push(0))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Push(18))
        assertEquals(2, host.snapshot()["lowCount"])
        assertEquals(2, host.snapshot()["highCount"])
        assertEquals(5000, host.snapshot()["dominanceMilli"])
    }

    // Reset 复原：两侧计数清零，算珠归 0，优势度回落 0。
    @Test
    fun `ab17 reset clears both counts`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Reset)
        assertEquals(0, host.state().bead)
        assertEquals(0, host.snapshot()["lowCount"])
        assertEquals(0, host.snapshot()["highCount"])
        assertEquals(0, host.snapshot()["dominanceMilli"])
        assertEquals(0, host.snapshot()["sampleMilli"])
    }

    // 空态 Reset：事件计入 eventTotal，计数与状态不动。
    @Test
    fun `ab17 reset on empty`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Reset)
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["lowCount"])
        assertEquals(0, host.statsSnapshot()["highCount"])
    }

    // 钳制上界：200 钳到 24，clampCount +1，按钳后值算样本 10000。
    @Test
    fun `ab17 clamp upper bound`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(200))
        assertEquals(24, host.state().bead)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["highCount"])
    }

    // 钳制下界：-5 钳到 0，clampCount +1，按钳后值算样本 0。
    @Test
    fun `ab17 clamp lower bound`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(-5))
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["lowCount"])
    }

    // 钳后落侧：上界钳值算高、下界钳值算低，两侧各记一次。
    @Test
    fun `ab17 clamp uses clamped value for sample`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(200))
        host.dispatch(BeadBimodalEvent.Push(-5))
        assertEquals(1, host.snapshot()["highCount"])
        assertEquals(1, host.snapshot()["lowCount"])
        assertEquals(2, host.statsSnapshot()["beadClampCount"])
    }

    // 得分与优势度同值：基准五步后逐项相等。
    @Test
    fun `ab17 score milli equals dominance`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(12))
        host.dispatch(BeadBimodalEvent.Push(6))
        host.dispatch(BeadBimodalEvent.Push(0))
        host.dispatch(BeadBimodalEvent.Push(18))
        assertEquals(host.snapshot()["dominanceMilli"], host.snapshot()["scoreMilli"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 快照键序与 Model 字段派生顺序一致，五个键逐一在册。
    @Test
    fun `ab17 snapshot key order`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(6))
        assertEquals(
            listOf("sampleMilli", "lowCount", "highCount", "dominanceMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 不变式：仅 Push 序列下 eventTotal == lowCount + highCount。
    @Test
    fun `ab17 event total equals side breakdown`() {
        val host = BeadBimodalHost()
        host.dispatch(BeadBimodalEvent.Push(24))
        host.dispatch(BeadBimodalEvent.Push(6))
        host.dispatch(BeadBimodalEvent.Push(18))
        val s = host.statsSnapshot()
        assertEquals(s["eventTotal"], s["lowCount"]!! + s["highCount"]!!)
    }
}
