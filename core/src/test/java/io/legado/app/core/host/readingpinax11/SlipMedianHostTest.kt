package io.legado.app.core.host.readingpinax11

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax11 签条中位数状态机纯 JVM 单测。
 *
 * 判据回源 W627 §C：slips [0,36]；sampleMilli = round(10000.0*slips/36.0)；
 * 窗口最多 3 条，超了挤掉最旧；medianMilli 为排序后中位数
 * （3 条取第 2 条，2 条取两数之和整除 2，1 条取本身）；scoreMilli = medianMilli。
 * 断言按字段全等比对，改坏即红。
 */
class SlipMedianHostTest {

    // 空态：样本、中位数、窗口条数、综合分全 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `rp11 empty state sample zero and keys`() {
        val host = SlipMedianHost()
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
    fun `rp11 single sample median equals itself`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 两样本：偶数个取中间两数之和整除 2。12→3333，6→1667，均值 (1667+3333)/2=2500。
    @Test
    fun `rp11 two samples mean integer division`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(12))
        host.dispatch(SlipMedianEvent.Feed(6))
        assertEquals(1667, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 满窗三条：排序后取第 2 条。36/18/27 → 10000/5000/7500，排序 5000,7500,10000，中位 7500。
    @Test
    fun `rp11 three full window median middle`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(27))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 满窗后第四条挤掉最旧：10000 被挤出，余 5000/7500/2500，排序 2500,5000,7500，中位 5000。
    @Test
    fun `rp11 full window evicts oldest on fourth`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(27))
        host.dispatch(SlipMedianEvent.Feed(9))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 极值不带偏中位数：三条 5000 后推入 0，窗口 5000/5000/0，排序 0,5000,5000，中位仍 5000。
    @Test
    fun `rp11 outlier does not bias full window median`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // Reset 清空窗口：样本、中位数、条数、字段全部归零。
    @Test
    fun `rp11 reset clears window`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(27))
        host.dispatch(SlipMedianEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["medianMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(SlipMedianModel(), host.state())
    }

    // 基准序列一终态：36/18/27/9/30 → 终样本 8333，中位 7500，条数 3，综合分 7500。
    @Test
    fun `rp11 baseline sequence one final step`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(27))
        host.dispatch(SlipMedianEvent.Feed(9))
        host.dispatch(SlipMedianEvent.Feed(30))
        assertEquals(8333, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 基准序列一逐步演化：每步中位数与条数逐条命中权威基准。
    @Test
    fun `rp11 baseline sequence one stepwise medians`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        assertEquals(10000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        host.dispatch(SlipMedianEvent.Feed(18))
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
        host.dispatch(SlipMedianEvent.Feed(27))
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        host.dispatch(SlipMedianEvent.Feed(9))
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        host.dispatch(SlipMedianEvent.Feed(30))
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列二：12/6 → 3333/1667，中位 (1667+3333)/2=2500，条数 2；首步中位 3333。
    @Test
    fun `rp11 baseline sequence two median 2500`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(12))
        assertEquals(3333, host.snapshot()["sampleMilli"])
        assertEquals(3333, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        host.dispatch(SlipMedianEvent.Feed(6))
        assertEquals(1667, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 钳制上界：100 钳到 36，样本 10000，钳制计数 +1。
    @Test
    fun `rp11 clamp upper slips to 36`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(100))
        assertEquals(36, host.state().slips)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制下界：-3 钳到 0，样本 0，钳制计数 +1。
    @Test
    fun `rp11 clamp lower slips to zero`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(-3))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 折算只用钳制后的值：原始 100 若进公式得 27778，钳到 36 后样本必须是 10000。
    @Test
    fun `rp11 sample milli computed from clamped value`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(100))
        assertEquals(36, host.state().slips)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 综合分与中位数同源：序列一终态 scoreMilli 等于 medianMilli。
    @Test
    fun `rp11 score milli equals median milli`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(36))
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(27))
        host.dispatch(SlipMedianEvent.Feed(9))
        host.dispatch(SlipMedianEvent.Feed(30))
        assertEquals(host.snapshot()["medianMilli"], host.snapshot()["scoreMilli"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 钳制计数累加：一次上越界、一次下越界，各计一次。
    @Test
    fun `rp11 clamp count accumulates`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(100))
        host.dispatch(SlipMedianEvent.Feed(-100))
        assertEquals(2, host.statsSnapshot()["slipsClampCount"])
    }

    // 窗口增长：同值连推三条到满窗，第四条仍保持 3 条。
    @Test
    fun `rp11 repeated feed keeps window at three`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(18))
        assertEquals(2, host.snapshot()["windowCount"])
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(18))
        assertEquals(3, host.snapshot()["windowCount"])
        assertEquals(5000, host.snapshot()["medianMilli"])
    }

    // 不变式：eventTotal == successCount + idempotentCount（本包无拒绝路径）。
    @Test
    fun `rp11 invariant event total equals breakdown`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Feed(18))
        host.dispatch(SlipMedianEvent.Feed(27))
        host.dispatch(SlipMedianEvent.Reset)
        host.dispatch(SlipMedianEvent.Feed(-3))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 空态 Reset 算幂等：状态不变，idempotent +1，success 不加。
    @Test
    fun `rp11 reset on empty is idempotent`() {
        val host = SlipMedianHost()
        host.dispatch(SlipMedianEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
