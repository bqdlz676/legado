package io.legado.app.core.host.inkpalegreen6

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen6 粉痕洗染滞回状态机纯 JVM 单测。
 *
 * 判据回源 W619 §B：chalk [0,9]、wash [0,2]；
 * matte 滞回：2*chalk>=13 置真，2*chalk<10 回落转假，中间保持；
 * rich 滞回：2*chalk*wash>=10 置真，2*chalk*wash<7 回落转假，中间保持；
 * score = round(5000.0*chalk/9.0 + 3000.0*wash/2.0 + 1000.0*matte + 1000.0*rich)。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkWashHysteresisHostTest {

    // 空态：score 0.0，scoreMilli 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `ip6 empty state score zero and keys`() {
        val host = ChalkWashHysteresisHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("chalkMilli", "washMilli", "matteFlag", "richFlag", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准序列一第 1 次：9/2，18>=13 置 matte 真，36>=10 置 rich 真，score 10000。
    @Test
    fun `ip6 baseline seq1 first matte rich true`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        assertEquals(9, host.state().chalk)
        assertEquals(2, host.state().wash)
        assertTrue(host.state().matte)
        assertTrue(host.state().rich)
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 2 次：5/1，2*chalk=10 落在保持带，matte 保持真；乘积 10>=10 rich 真，score 6278。
    @Test
    fun `ip6 baseline seq1 second matte holds in band`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        host.push(5, 1)
        assertTrue(host.state().matte)
        assertTrue(host.state().rich)
        assertEquals(6278, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 3 次：4/2，2*chalk=8<10 matte 回落转假；乘积 16>=10 rich 真，score 6222。
    @Test
    fun `ip6 baseline seq1 third matte falls false`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        host.push(5, 1)
        host.push(4, 2)
        assertFalse(host.state().matte)
        assertTrue(host.state().rich)
        assertEquals(6222, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 1 次：冷启动 3/1，2*chalk=6<10 matte 假，乘积 6<7 rich 假，score 3167。
    @Test
    fun `ip6 baseline seq2 cold start both false`() {
        val host = ChalkWashHysteresisHost()
        host.push(3, 1)
        assertFalse(host.state().matte)
        assertFalse(host.state().rich)
        assertEquals(3167, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 2 次：7/1，14>=13 matte 真，乘积 14>=10 rich 真，score 7389。
    @Test
    fun `ip6 baseline seq2 second both true`() {
        val host = ChalkWashHysteresisHost()
        host.push(3, 1)
        host.push(7, 1)
        assertTrue(host.state().matte)
        assertTrue(host.state().rich)
        assertEquals(7389, host.snapshot()["scoreMilli"])
    }

    // 保持带内不变：置真后推 5/1，2*chalk=10 落在 [10,13)，matte 仍为真。
    @Test
    fun `ip6 matte holds in middle band after set true`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        assertTrue(host.state().matte)
        host.push(5, 1)
        assertTrue(host.state().matte)
    }

    // 跌破回落转假：置真后推 3/2，2*chalk=6<10，matte 转假。
    @Test
    fun `ip6 matte falls below off threshold`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        assertTrue(host.state().matte)
        host.push(3, 2)
        assertFalse(host.state().matte)
    }

    // 冷启动不误置真：空态推 5/1，2*chalk=10 在保持带，matte 必须保持假。
    @Test
    fun `ip6 cold start middle band does not set matte true`() {
        val host = ChalkWashHysteresisHost()
        host.push(5, 1)
        assertFalse(host.state().matte)
    }

    // rich 保持带：置真后推 4/1，乘积 8 落在 [7,10)，rich 仍为真。
    @Test
    fun `ip6 rich holds in middle band after set true`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        assertTrue(host.state().rich)
        host.push(4, 1)
        assertTrue(host.state().rich)
    }

    // rich 跌破回落：置真后推 3/1，乘积 6<7，rich 转假。
    @Test
    fun `ip6 rich falls below off threshold`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        assertTrue(host.state().rich)
        host.push(3, 1)
        assertFalse(host.state().rich)
    }

    // reset 归位：置高后 reset，回到全零全 false，两个 flag 一并清零。
    @Test
    fun `ip6 reset restores empty and clears flags`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        host.reset()
        assertEquals(ChalkWashHysteresisModel(0, 0, false, false), host.state())
        assertFalse(host.state().matte)
        assertFalse(host.state().rich)
    }

    // reset 计数归零：置高产生 success 与 flag 计数后 reset，全部计数回到 0。
    @Test
    fun `ip6 reset clears all counts`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        host.reset()
        val s = host.statsSnapshot()
        assertEquals(0, s["eventTotal"])
        assertEquals(0, s["matteCount"])
        assertEquals(0, s["richCount"])
        assertEquals(0, s["successCount"])
        assertEquals(0, s["idempotentCount"])
        assertEquals(0, s["chalkClampCount"])
        assertEquals(0, s["washClampCount"])
    }

    // 钳制上界：chalk 钳 9、wash 钳 2，各计一次 clamp。
    @Test
    fun `ip6 clamp upper bounds`() {
        val host = ChalkWashHysteresisHost()
        host.push(15, 9)
        assertEquals(9, host.state().chalk)
        assertEquals(2, host.state().wash)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.statsSnapshot()["washClampCount"])
    }

    // 钳制下界：负入参把两字段都钳回 0。
    @Test
    fun `ip6 clamp lower bounds`() {
        val host = ChalkWashHysteresisHost()
        host.push(-2, -3)
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.state().wash)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.statsSnapshot()["washClampCount"])
    }

    // 钳制计数按字段分别累加：第一次只钳 chalk，第二次只钳 wash。
    @Test
    fun `ip6 clamp counts accumulate per field`() {
        val host = ChalkWashHysteresisHost()
        host.push(15, 1)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(0, host.statsSnapshot()["washClampCount"])
        host.push(2, -3)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.statsSnapshot()["washClampCount"])
    }

    // flag 计数：满值接受且非幂等，matteCount 与 richCount 各 +1。
    @Test
    fun `ip6 flag counts increment on accepted change`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        assertEquals(1, host.statsSnapshot()["matteCount"])
        assertEquals(1, host.statsSnapshot()["richCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：9/2 → 再 push 1/0 = 1/0，双假，score 556。
    @Test
    fun `ip6 multi event final score and snapshot`() {
        val host = ChalkWashHysteresisHost()
        host.push(9, 2)
        host.push(1, 0)
        assertEquals(1, host.state().chalk)
        assertEquals(0, host.state().wash)
        assertFalse(host.state().matte)
        assertFalse(host.state().rich)
        assertEquals(556, host.snapshot()["scoreMilli"])
    }
}
