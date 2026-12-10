package io.legado.app.core.host.readingpinax12

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax12 签条滑移抖动状态机纯 JVM 单测。
 *
 * 判据回源 W631 §C：slips [0,36]；sampleMilli = round(10000.0 * slips / 36.0)；
 * deltaMilli = |sampleMilli - 上一样本|（首样本 0）；窗口最多 3 条 |delta|，
 * 满则挤最旧；scoreMilli = 窗口 |delta| 之和整除条数。
 * 断言按字段全等比对，改坏即红。
 */
class SlipJitterHostTest {

    // 空态：四个派生字段全 0，事件总数 0，键序与 Model 派生字段一致。
    @Test
    fun `rp12 empty state zeros and keys`() {
        val host = SlipJitterHost()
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

    // 基准第 1 步：slips 36 → sample 10000，首样本 delta 0，窗口 1 条，score 0。
    @Test
    fun `rp12 baseline step one`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准第 2 步：slips 18 → sample 5000，delta 5000，窗口 2 条，score 2500。
    @Test
    fun `rp12 baseline step two`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["deltaMilli"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 基准第 3 步：slips 27 → sample 7500，delta 2500，窗口 3 条，score 2500。
    @Test
    fun `rp12 baseline step three`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Push(27))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["deltaMilli"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准第 4 步：slips 9 → sample 2500，delta 5000，挤掉最旧 0，score 4166。
    @Test
    fun `rp12 baseline step four`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Push(27))
        host.dispatch(SlipJitterEvent.Push(9))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["deltaMilli"])
        assertEquals(4166, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 首样本 delta 恒为 0：单推 slips 18，sample 5000，delta 0，窗口 1 条。
    @Test
    fun `rp12 first sample delta zero`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(18))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 相邻两次等值：第二次 sample 不变，delta 0，窗口 2 条，score 0。
    @Test
    fun `rp12 adjacent equal delta zero`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Push(18))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 窗口未满 1 条：单推时 score 等于窗口内唯一 |delta|（首样本为 0）。
    @Test
    fun `rp12 window single entry score equals delta`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        assertEquals(1, host.snapshot()["windowCount"])
        assertEquals(host.snapshot()["deltaMilli"], host.snapshot()["scoreMilli"])
    }

    // 窗口未满 2 条：36 → 0，delta 10000，score = (0+10000)/2 = 5000。
    @Test
    fun `rp12 window two entries average`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["deltaMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 满 3 条后挤掉最旧：0,36,18,27，末步窗口 [10000,5000,2500]，score 5833。
    @Test
    fun `rp12 full window evicts oldest`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(0))
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Push(27))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["deltaMilli"])
        assertEquals(5833, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // Reset 清 prev 与窗口：三步后 Reset，再推 36 视同首样本，delta 0、窗口 1 条。
    @Test
    fun `rp12 reset clears prev and window`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Push(27))
        host.dispatch(SlipJitterEvent.Reset)
        host.dispatch(SlipJitterEvent.Push(36))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // Reset 复原模型：置高后 Reset，回到全零初始态，窗口计数 0。
    @Test
    fun `rp12 reset restores empty model`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Reset)
        assertEquals(SlipJitterModel(), host.state())
        assertEquals(0, host.snapshot()["windowCount"])
    }

    // 钳制上界：200 钳到 36，样本按钳后值 10000，clampCount +1。
    @Test
    fun `rp12 clamp upper bound`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(200))
        assertEquals(36, host.state().slips)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制下界：-9 钳到 0，样本 0，clampCount +1。
    @Test
    fun `rp12 clamp lower bound`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(-9))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制累计：连续两次越界各计一次，终态落在下界 0，样本按钳后值。
    @Test
    fun `rp12 clamp count accumulates and uses clamped value`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(200))
        host.dispatch(SlipJitterEvent.Push(-200))
        assertEquals(2, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.state().slips)
        assertEquals(0, host.snapshot()["sampleMilli"])
    }

    // 不变式：只推 Push 时，eventTotal == successCount。
    @Test
    fun `rp12 invariant event total equals success`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(18))
        host.dispatch(SlipJitterEvent.Push(27))
        assertEquals(host.statsSnapshot()["eventTotal"], host.statsSnapshot()["successCount"])
    }

    // 快照键序：sampleMilli、deltaMilli、scoreMilli、windowCount。
    @Test
    fun `rp12 snapshot key order`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(9))
        assertEquals(
            listOf("sampleMilli", "deltaMilli", "scoreMilli", "windowCount"),
            host.snapshot().keys.toList(),
        )
    }

    // 连续多事件终态：36,9,18 → slips 18，sample 5000，delta 2500，score 3333。
    @Test
    fun `rp12 multi event final state`() {
        val host = SlipJitterHost()
        host.dispatch(SlipJitterEvent.Push(36))
        host.dispatch(SlipJitterEvent.Push(9))
        host.dispatch(SlipJitterEvent.Push(18))
        assertEquals(18, host.state().slips)
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["deltaMilli"])
        assertEquals(3333, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }
}
