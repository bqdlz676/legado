package io.legado.app.core.host.readingchartarium6

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium6 纸页边距滞回状态机纯 JVM 单测。
 *
 * 判据回源 W619 §C：sheets [0,40]、margin [0,14]；
 * packed 滞回：sheets>=30 置真，sheets<24 回落转假，中间保持；
 * dense 滞回：sheets*margin>=320 置真，sheets*margin<260 回落转假，中间保持；
 * score = round(4500.0*sheets/40.0 + 3500.0*margin/14.0 + 1000.0*packed + 1000.0*dense)。
 * 断言按字段全等比对，改坏即红。
 */
class SheetMarginHysteresisHostTest {

    // 空态：score 0.0，scoreMilli 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `rc6 empty state score zero and keys`() {
        val host = SheetMarginHysteresisHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sheetsMilli", "marginMilli", "packedFlag", "denseFlag", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准序列一第 1 次：34/10，34>=30 置 packed 真，乘积 340>=320 置 dense 真，score 8325。
    @Test
    fun `rc6 baseline seq1 first packed dense true`() {
        val host = SheetMarginHysteresisHost()
        host.push(34, 10)
        assertEquals(34, host.state().sheets)
        assertEquals(10, host.state().margin)
        assertTrue(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(8325, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 2 次：26/11，sheets 落在保持带 packed 保持真；乘积 286 在保持带 dense 保持真，score 7675。
    @Test
    fun `rc6 baseline seq1 second both hold in band`() {
        val host = SheetMarginHysteresisHost()
        host.push(34, 10)
        host.push(26, 11)
        assertTrue(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(7675, host.snapshot()["scoreMilli"])
    }

    // 基准序列一第 3 次：20/13，20<24 packed 回落转假；乘积 260 未跌破 260，dense 保持真，score 6500。
    @Test
    fun `rc6 baseline seq1 third packed falls false`() {
        val host = SheetMarginHysteresisHost()
        host.push(34, 10)
        host.push(26, 11)
        host.push(20, 13)
        assertFalse(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(6500, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 1 次：40/14 双真，score 10000。
    @Test
    fun `rc6 baseline seq2 first both true`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        assertTrue(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二第 2 次：28/10，sheets 28 在保持带 packed 真，乘积 280 在保持带 dense 真，score 7650。
    @Test
    fun `rc6 baseline seq2 second both hold`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        host.push(28, 10)
        assertTrue(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(7650, host.snapshot()["scoreMilli"])
    }

    // packed 保持带：置真后推 26/11，sheets 26 落在 [24,30)，packed 仍为真。
    @Test
    fun `rc6 packed holds in middle band after set true`() {
        val host = SheetMarginHysteresisHost()
        host.push(34, 10)
        assertTrue(host.state().packed)
        host.push(26, 11)
        assertTrue(host.state().packed)
    }

    // packed 跌破回落：置真后推 20/13，sheets 20<24，packed 转假。
    @Test
    fun `rc6 packed falls below off threshold`() {
        val host = SheetMarginHysteresisHost()
        host.push(34, 10)
        assertTrue(host.state().packed)
        host.push(20, 13)
        assertFalse(host.state().packed)
    }

    // 冷启动不误置真：空态推 26/11，sheets 26 在保持带，packed 必须保持假。
    @Test
    fun `rc6 cold start middle band does not set packed true`() {
        val host = SheetMarginHysteresisHost()
        host.push(26, 11)
        assertFalse(host.state().packed)
    }

    // dense 保持带：置真后推 28/10，乘积 280 落在 [260,320)，dense 仍为真。
    @Test
    fun `rc6 dense holds in middle band after set true`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        assertTrue(host.state().dense)
        host.push(28, 10)
        assertTrue(host.state().dense)
    }

    // dense 跌破回落：置真后推 20/8，乘积 160<260，dense 转假。
    @Test
    fun `rc6 dense falls below off threshold`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        assertTrue(host.state().dense)
        host.push(20, 8)
        assertFalse(host.state().dense)
    }

    // reset 归位：置高后 reset，回到全零全 false，两个 flag 一并清零。
    @Test
    fun `rc6 reset restores empty and clears flags`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        host.reset()
        assertEquals(SheetMarginHysteresisModel(0, 0, false, false), host.state())
        assertFalse(host.state().packed)
        assertFalse(host.state().dense)
    }

    // reset 计数归零：置高产生 success 与 flag 计数后 reset，全部计数回到 0。
    @Test
    fun `rc6 reset clears all counts`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        host.reset()
        val s = host.statsSnapshot()
        assertEquals(0, s["eventTotal"])
        assertEquals(0, s["packedCount"])
        assertEquals(0, s["denseCount"])
        assertEquals(0, s["successCount"])
        assertEquals(0, s["idempotentCount"])
        assertEquals(0, s["sheetsClampCount"])
        assertEquals(0, s["marginClampCount"])
    }

    // 钳制上界：sheets 钳 40、margin 钳 14，各计一次 clamp。
    @Test
    fun `rc6 clamp upper bounds`() {
        val host = SheetMarginHysteresisHost()
        host.push(50, 20)
        assertEquals(40, host.state().sheets)
        assertEquals(14, host.state().margin)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(1, host.statsSnapshot()["marginClampCount"])
    }

    // 钳制下界：负入参把两字段都钳回 0。
    @Test
    fun `rc6 clamp lower bounds`() {
        val host = SheetMarginHysteresisHost()
        host.push(-5, -6)
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.state().margin)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(1, host.statsSnapshot()["marginClampCount"])
    }

    // 钳制计数按字段分别累加：第一次只钳 sheets，第二次只钳 margin。
    @Test
    fun `rc6 clamp counts accumulate per field`() {
        val host = SheetMarginHysteresisHost()
        host.push(50, 10)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(0, host.statsSnapshot()["marginClampCount"])
        host.push(20, -6)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(1, host.statsSnapshot()["marginClampCount"])
    }

    // flag 计数：满值接受且非幂等，packedCount 与 denseCount 各 +1。
    @Test
    fun `rc6 flag counts increment on accepted change`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        assertEquals(1, host.statsSnapshot()["packedCount"])
        assertEquals(1, host.statsSnapshot()["denseCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：40/14 → 再 push 2/0 = 2/0，双假，score 225。
    @Test
    fun `rc6 multi event final score and snapshot`() {
        val host = SheetMarginHysteresisHost()
        host.push(40, 14)
        host.push(2, 0)
        assertEquals(2, host.state().sheets)
        assertEquals(0, host.state().margin)
        assertFalse(host.state().packed)
        assertFalse(host.state().dense)
        assertEquals(225, host.snapshot()["scoreMilli"])
    }
}
