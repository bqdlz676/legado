package io.legado.app.core.host.shelfabacus14

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus14 算珠中位数状态机纯 JVM 单测。
 *
 * 判据回源 W627 §A：bead [0,24]；sampleMilli = round(10000.0*bead/24.0)；
 * 窗口最多 3 条，超了挤掉最旧；medianMilli 为排序后中位数
 * （3 条取第 2 条，2 条取两数之和整除 2，1 条取本身）；scoreMilli = medianMilli。
 * 断言按字段全等比对，改坏即红。
 */
class BeadMedianHostTest {

    // 空态：样本、中位数、窗口条数、综合分全 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `ab14 empty state sample zero and keys`() {
        val host = BeadMedianHost()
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
    fun `ab14 single sample median equals itself`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 两样本：偶数个取中间两数之和整除 2。9→3750，3→1250，均值 (1250+3750)/2=2500。
    @Test
    fun `ab14 two samples mean integer division`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(9))
        host.dispatch(BeadMedianEvent.Feed(3))
        assertEquals(1250, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 满窗三条：排序后取第 2 条。24/12/18 → 10000/5000/7500，排序 5000,7500,10000，中位 7500。
    @Test
    fun `ab14 three full window median middle`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(18))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 满窗后第四条挤掉最旧：10000 被挤出，余 5000/7500/2500，排序 2500,5000,7500，中位 5000。
    @Test
    fun `ab14 full window evicts oldest on fourth`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(18))
        host.dispatch(BeadMedianEvent.Feed(6))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 极值不带偏中位数：三条 5000 后推入 0，窗口 5000/5000/0，排序 0,5000,5000，中位仍 5000。
    @Test
    fun `ab14 outlier does not bias full window median`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // Reset 清空窗口：样本、中位数、条数、字段全部归零。
    @Test
    fun `ab14 reset clears window`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(18))
        host.dispatch(BeadMedianEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["medianMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(BeadMedianModel(), host.state())
    }

    // 基准序列一终态：24/12/18/6/21 → 终样本 8750，中位 7500，条数 3，综合分 7500。
    @Test
    fun `ab14 baseline sequence one final step`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(18))
        host.dispatch(BeadMedianEvent.Feed(6))
        host.dispatch(BeadMedianEvent.Feed(21))
        assertEquals(8750, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 基准序列一逐步演化：每步中位数与条数逐条命中权威基准。
    @Test
    fun `ab14 baseline sequence one stepwise medians`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        assertEquals(10000, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        host.dispatch(BeadMedianEvent.Feed(12))
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
        host.dispatch(BeadMedianEvent.Feed(18))
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        host.dispatch(BeadMedianEvent.Feed(6))
        assertEquals(5000, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
        host.dispatch(BeadMedianEvent.Feed(21))
        assertEquals(7500, host.snapshot()["medianMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列二：9/3 → 3750/1250，中位 (1250+3750)/2=2500，条数 2。
    @Test
    fun `ab14 baseline sequence two median 2500`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(9))
        assertEquals(3750, host.snapshot()["sampleMilli"])
        assertEquals(3750, host.snapshot()["medianMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
        host.dispatch(BeadMedianEvent.Feed(3))
        assertEquals(1250, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["medianMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 钳制上界：200 钳到 24，样本 10000，钳制计数 +1。
    @Test
    fun `ab14 clamp upper bead to 24`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(200))
        assertEquals(24, host.state().bead)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制下界：-5 钳到 0，样本 0，钳制计数 +1。
    @Test
    fun `ab14 clamp lower bead to zero`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(-5))
        assertEquals(0, host.state().bead)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 折算只用钳制后的值：原始 100 若进公式得 41667，钳到 24 后样本必须是 10000。
    @Test
    fun `ab14 sample milli computed from clamped value`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(100))
        assertEquals(24, host.state().bead)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 综合分与中位数同源：序列一终态 scoreMilli 等于 medianMilli。
    @Test
    fun `ab14 score milli equals median milli`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(24))
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(18))
        host.dispatch(BeadMedianEvent.Feed(6))
        host.dispatch(BeadMedianEvent.Feed(21))
        assertEquals(host.snapshot()["medianMilli"], host.snapshot()["scoreMilli"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 钳制计数累加：一次上越界、一次下越界，各计一次。
    @Test
    fun `ab14 clamp count accumulates`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(200))
        host.dispatch(BeadMedianEvent.Feed(-200))
        assertEquals(2, host.statsSnapshot()["beadClampCount"])
    }

    // 窗口增长：同值连推三条到满窗，第四条仍保持 3 条。
    @Test
    fun `ab14 repeated feed keeps window at three`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(12))
        assertEquals(2, host.snapshot()["windowCount"])
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(12))
        assertEquals(3, host.snapshot()["windowCount"])
        assertEquals(5000, host.snapshot()["medianMilli"])
    }

    // 不变式：eventTotal == successCount + idempotentCount（本包无拒绝路径）。
    @Test
    fun `ab14 invariant event total equals breakdown`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Feed(12))
        host.dispatch(BeadMedianEvent.Feed(18))
        host.dispatch(BeadMedianEvent.Reset)
        host.dispatch(BeadMedianEvent.Feed(-5))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 空态 Reset 算幂等：状态不变，idempotent +1，success 不加。
    @Test
    fun `ab14 reset on empty is idempotent`() {
        val host = BeadMedianHost()
        host.dispatch(BeadMedianEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
