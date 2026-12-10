package io.legado.app.core.host.inkchromeoxide11

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide11 铬灰中位数状态机纯 JVM 单测。
 *
 * 判据回源 W627 §B：chrome [0,10]；sampleMilli = chrome*1000；
 * 窗口最多 3 条，超了挤掉最旧；medianMilli 为排序后中位数
 * （3 条取第 2 条，2 条取两数之和整除 2，1 条取本身）；scoreMilli = medianMilli。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeMedianHostTest {

    // 空态：样本、中位数、窗口条数、综合分全 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `io11 empty state sample zero and keys`() {
        val host = ChromeMedianHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["medianMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "medianMilli", "windowCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 单样本：中位数等于样本本身，窗口条数 1，综合分跟随中位数。
    @Test
    fun `io11 single sample median equals itself`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 两样本：偶数个取中间两数之和整除 2。5→5000，2→2000，均值 (2000+5000)/2=3500。
    @Test
    fun `io11 two samples mean integer division`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(2))
        assertEquals(2000, host.snapshot()["sampleMilli"])
        assertEquals(3500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 满窗三条：排序后取第 2 条。10/4/7 → 10000/4000/7000，排序 4000,7000,10000，中位 7000。
    @Test
    fun `io11 three full window median middle`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        host.dispatch(ChromeMedianEvent.Feed(4))
        host.dispatch(ChromeMedianEvent.Feed(7))
        assertEquals(7000, host.snapshot()["sampleMilli"])
        assertEquals(7000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 满窗后第四条挤掉最旧：10000 被挤出，余 4000/7000/1000，排序 1000,4000,7000，中位 4000。
    @Test
    fun `io11 full window evicts oldest on fourth`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        host.dispatch(ChromeMedianEvent.Feed(4))
        host.dispatch(ChromeMedianEvent.Feed(7))
        host.dispatch(ChromeMedianEvent.Feed(1))
        assertEquals(1000, host.snapshot()["sampleMilli"])
        assertEquals(4000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 极值不带偏中位数：三条 5000 后推入 0，窗口 5000/5000/0，排序 0,5000,5000，中位仍 5000。
    @Test
    fun `io11 outlier does not bias full window median`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // Reset 清空窗口：样本、中位数、条数、字段全部归零。
    @Test
    fun `io11 reset clears window`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        host.dispatch(ChromeMedianEvent.Feed(4))
        host.dispatch(ChromeMedianEvent.Feed(7))
        host.dispatch(ChromeMedianEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["medianMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(ChromeMedianModel(), host.state())
    }

    // 基准序列一终态：10/4/7/1/9 → 终样本 9000，中位 7000，条数 3，综合分 7000。
    @Test
    fun `io11 baseline sequence one final step`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        host.dispatch(ChromeMedianEvent.Feed(4))
        host.dispatch(ChromeMedianEvent.Feed(7))
        host.dispatch(ChromeMedianEvent.Feed(1))
        host.dispatch(ChromeMedianEvent.Feed(9))
        assertEquals(9000, host.snapshot()["sampleMilli"])
        assertEquals(7000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 基准序列一逐步演化：每步中位数与条数逐条命中权威基准。
    @Test
    fun `io11 baseline sequence one stepwise medians`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        assertEquals(10000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        host.dispatch(ChromeMedianEvent.Feed(4))
        assertEquals(7000, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
        host.dispatch(ChromeMedianEvent.Feed(7))
        assertEquals(7000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        host.dispatch(ChromeMedianEvent.Feed(1))
        assertEquals(4000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        host.dispatch(ChromeMedianEvent.Feed(9))
        assertEquals(7000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列二：5/2 → 5000/2000，中位 (2000+5000)/2=3500，条数 2；首步中位 5000。
    @Test
    fun `io11 baseline sequence two median 3500`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        host.dispatch(ChromeMedianEvent.Feed(2))
        assertEquals(2000, host.snapshot()["sampleMilli"])
        assertEquals(3500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 钳制上界：100 钳到 10，样本 10000，钳制计数 +1。
    @Test
    fun `io11 clamp upper chrome to 10`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(100))
        assertEquals(10, host.state().chrome)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制下界：-5 钳到 0，样本 0，钳制计数 +1。
    @Test
    fun `io11 clamp lower chrome to zero`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(-5))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 折算只用钳制后的值：原始 100 若进公式得 100000，钳到 10 后样本必须是 10000。
    @Test
    fun `io11 sample milli computed from clamped value`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(100))
        assertEquals(10, host.state().chrome)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 综合分与中位数同源：序列一终态 scoreMilli 等于 medianMilli。
    @Test
    fun `io11 score milli equals median milli`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(10))
        host.dispatch(ChromeMedianEvent.Feed(4))
        host.dispatch(ChromeMedianEvent.Feed(7))
        host.dispatch(ChromeMedianEvent.Feed(1))
        host.dispatch(ChromeMedianEvent.Feed(9))
        assertEquals(host.snapshot()["medianMilli"], host.snapshot()["scoreMilli"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 钳制计数累加：一次上越界、一次下越界，各计一次。
    @Test
    fun `io11 clamp count accumulates`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(100))
        host.dispatch(ChromeMedianEvent.Feed(-100))
        assertEquals(2, host.statsSnapshot()["chromeClampCount"])
    }

    // 窗口增长：同值连推三条到满窗，第四条仍保持 3 条。
    @Test
    fun `io11 repeated feed keeps window at three`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(5))
        assertEquals(2, host.snapshot()["windowCount"])
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(5))
        assertEquals(3, host.snapshot()["windowCount"])
        assertEquals(5000, host.snapshot()["medianMilli"])
    }

    // 不变式：eventTotal == successCount + idempotentCount（本包无拒绝路径）。
    @Test
    fun `io11 invariant event total equals breakdown`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Feed(5))
        host.dispatch(ChromeMedianEvent.Feed(7))
        host.dispatch(ChromeMedianEvent.Reset)
        host.dispatch(ChromeMedianEvent.Feed(-5))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 空态 Reset 算幂等：状态不变，idempotent +1，success 不加。
    @Test
    fun `io11 reset on empty is idempotent`() {
        val host = ChromeMedianHost()
        host.dispatch(ChromeMedianEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
