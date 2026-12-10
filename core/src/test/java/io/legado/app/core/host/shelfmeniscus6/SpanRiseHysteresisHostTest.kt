package io.legado.app.core.host.shelfmeniscus6

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus6 跨距拱起滞回状态机纯 JVM 单测。
 *
 * 判据回源 W619 §A：span [0,20]、rise [0,14]；
 * broad 滞回：span*rise>=180 置真，span*rise<120 回落转假，中间保持；
 * steep 滞回：5*rise>=3*span 置真，5*rise<2*span 回落转假，中间保持；
 * score = round(4000.0*span/20.0 + 3000.0*rise/14.0 + 1500.0*broad + 1500.0*steep)。
 * 断言按字段全等比对，改坏即红。
 */
class SpanRiseHysteresisHostTest {

    // 空态：score 0.0，scoreMilli 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `sm6 empty state score zero and keys`() {
        val host = SpanRiseHysteresisHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("spanMilli", "riseMilli", "broadFlag", "steepFlag", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准序列一第 1 次：15/12，乘积 180 置 broad 真，60>=45 置 steep 真，score 8571。
    @Test
    fun `sm6 baseline seq1 first broad steep true`() {
        val host = SpanRiseHysteresisHost()
        host.push(15, 12)
        assertEquals(15, host.state().span)
        assertEquals(12, host.state().rise)
        assertTrue(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(8571, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 2 次：12/10，乘积 120 落在保持带，broad 保持真；50>=36 steep 真，score 7543。
    @Test
    fun `sm6 baseline seq1 second broad holds in band`() {
        val host = SpanRiseHysteresisHost()
        host.push(15, 12)
        host.push(12, 10)
        assertTrue(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(7543, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 3 次：10/9，乘积 90<120 broad 回落转假；45>=30 steep 仍真，score 5429。
    @Test
    fun `sm6 baseline seq1 third broad falls false`() {
        val host = SpanRiseHysteresisHost()
        host.push(15, 12)
        host.push(12, 10)
        host.push(10, 9)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(5429, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：16/14 双真 score 9200；6/4 乘积 24 broad 转假，20>=12 steep 保持真，score 3557。
    @Test
    fun `sm6 baseline seq2 high then drop steep holds`() {
        val host = SpanRiseHysteresisHost()
        host.push(16, 14)
        assertTrue(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(9200, host.snapshot()["scoreMilli"])
        host.push(6, 4)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(3557, host.snapshot()["scoreMilli"])
    }

    // 基准序列三：冷启动 9/14 乘积 126 在保持带，broad 不误置真；70>=27 steep 真，score 6300；
    // 重复一次保持 6300；4/7 乘积 28 broad 仍假，35>=12 steep 真，score 3800。
    @Test
    fun `sm6 baseline seq3 cold start broad middle stays false`() {
        val host = SpanRiseHysteresisHost()
        host.push(9, 14)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(6300, host.snapshot()["scoreMilli"])
        host.push(9, 14)
        assertFalse(host.state().broad)
        assertEquals(6300, host.snapshot()["scoreMilli"])
        host.push(4, 7)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
        assertEquals(3800, host.snapshot()["scoreMilli"])
    }

    // 保持带内不变：先 20/14 置 broad 真，再 12/12 乘积 144 落在 [120,180)，broad 仍为真。
    @Test
    fun `sm6 broad holds in middle band after set true`() {
        val host = SpanRiseHysteresisHost()
        host.push(20, 14)
        assertTrue(host.state().broad)
        host.push(12, 12)
        assertTrue(host.state().broad)
    }

    // 跌破回落转假：置真后推到乘积 60<120，broad 转假；steep 40>=36 仍真。
    @Test
    fun `sm6 broad falls below off threshold`() {
        val host = SpanRiseHysteresisHost()
        host.push(20, 14)
        assertTrue(host.state().broad)
        host.push(10, 6)
        assertFalse(host.state().broad)
        assertTrue(host.state().steep)
    }

    // 冷启动不误置真：空态推 9/14 乘积 126 在保持带，broad 必须保持假，不得被中间值置真。
    @Test
    fun `sm6 cold start middle band does not set broad true`() {
        val host = SpanRiseHysteresisHost()
        host.push(9, 14)
        assertFalse(host.state().broad)
    }

    // reset 归位：置高后 reset，回到全零全 false，两个 flag 一并清零。
    @Test
    fun `sm6 reset restores empty and clears flags`() {
        val host = SpanRiseHysteresisHost()
        host.push(20, 14)
        host.reset()
        assertEquals(SpanRiseHysteresisModel(0, 0, false, false), host.state())
        assertFalse(host.state().broad)
        assertFalse(host.state().steep)
    }

    // reset 计数归零：置高产生 success 与 flag 计数后 reset，全部计数回到 0。
    @Test
    fun `sm6 reset clears all counts`() {
        val host = SpanRiseHysteresisHost()
        host.push(20, 14)
        host.reset()
        val s = host.statsSnapshot()
        assertEquals(0, s["eventTotal"])
        assertEquals(0, s["broadCount"])
        assertEquals(0, s["steepCount"])
        assertEquals(0, s["successCount"])
        assertEquals(0, s["idempotentCount"])
        assertEquals(0, s["spanClampCount"])
        assertEquals(0, s["riseClampCount"])
    }

    // 钳制上界：span 钳 20、rise 钳 14，各计一次 clamp。
    @Test
    fun `sm6 clamp upper bounds`() {
        val host = SpanRiseHysteresisHost()
        host.push(25, 15)
        assertEquals(20, host.state().span)
        assertEquals(14, host.state().rise)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(1, host.statsSnapshot()["riseClampCount"])
    }

    // 钳制下界：负入参把两字段都钳回 0。
    @Test
    fun `sm6 clamp lower bounds`() {
        val host = SpanRiseHysteresisHost()
        host.push(-3, -5)
        assertEquals(0, host.state().span)
        assertEquals(0, host.state().rise)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(1, host.statsSnapshot()["riseClampCount"])
    }

    // 钳制计数按字段分别累加：第一次只钳 span，第二次只钳 rise。
    @Test
    fun `sm6 clamp counts accumulate per field`() {
        val host = SpanRiseHysteresisHost()
        host.push(25, 7)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(0, host.statsSnapshot()["riseClampCount"])
        host.push(2, -5)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(1, host.statsSnapshot()["riseClampCount"])
    }

    // steep 置真基线：6/8，40>=18 真；乘积 48<120 broad 假。
    @Test
    fun `sm6 steep set true baseline`() {
        val host = SpanRiseHysteresisHost()
        host.push(6, 8)
        assertTrue(host.state().steep)
        assertFalse(host.state().broad)
        assertEquals(1, host.statsSnapshot()["steepCount"])
    }

    // flag 计数：满值接受且非幂等，broadCount 与 steepCount 各 +1。
    @Test
    fun `sm6 flag counts increment on accepted change`() {
        val host = SpanRiseHysteresisHost()
        host.push(20, 14)
        assertEquals(1, host.statsSnapshot()["broadCount"])
        assertEquals(1, host.statsSnapshot()["steepCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 不变式：eventTotal == success + idempotent（本包无拒绝路径）。
    @Test
    fun `sm6 invariant event total equals breakdown`() {
        val host = SpanRiseHysteresisHost()
        host.push(12, 8)
        host.push(12, 8)
        host.push(-1, 5)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 连续多事件终态：9/14 → 再 push 2/0 = 2/0，broad 假、steep 假，score 400。
    @Test
    fun `sm6 multi event final score and snapshot`() {
        val host = SpanRiseHysteresisHost()
        host.push(9, 14)
        host.push(2, 0)
        assertEquals(2, host.state().span)
        assertEquals(0, host.state().rise)
        assertFalse(host.state().broad)
        assertFalse(host.state().steep)
        assertEquals(400, host.snapshot()["scoreMilli"])
    }
}
