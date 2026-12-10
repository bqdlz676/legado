package io.legado.app.core.host.shelfabacus16

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus16 算珠抖动状态机纯 JVM 单测。
 *
 * 判据回源 W631 §A：bead [0,24]；sampleMilli = round(10000.0 * bead / 24.0)；
 * deltaMilli = |sampleMilli - 上一样本|（首样本 0）；窗口最多 3 条 |delta|，
 * 满则挤最旧；scoreMilli = 窗口 |delta| 之和整除条数。
 * 断言按字段全等比对，改坏即红。
 */
class BeadJitterHostTest {

    // 空态：四个派生字段全 0，事件总数 0，键序与 Model 派生字段一致。
    @Test
    fun `ab16 empty state zeros and keys`() {
        val host = BeadJitterHost()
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

    // 基准第 1 步：bead 24 → sample 10000，首样本 delta 0，窗口 1 条，score 0。
    @Test
    fun `ab16 baseline step one`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准第 2 步：bead 12 → sample 5000，delta 5000，窗口 2 条，score 2500。
    @Test
    fun `ab16 baseline step two`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["deltaMilli"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 基准第 3 步：bead 18 → sample 7500，delta 2500，窗口 3 条，score 2500。
    @Test
    fun `ab16 baseline step three`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Push(18))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["deltaMilli"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准第 4 步：bead 6 → sample 2500，delta 5000，挤掉最旧 0，score 4166。
    @Test
    fun `ab16 baseline step four`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Push(18))
        host.dispatch(BeadJitterEvent.Push(6))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["deltaMilli"])
        assertEquals(4166, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 首样本 delta 恒为 0：单推 bead 12，sample 5000，delta 0，窗口 1 条。
    @Test
    fun `ab16 first sample delta zero`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(12))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 相邻两次等值：第二次 sample 不变，delta 0，窗口 2 条，score 0。
    @Test
    fun `ab16 adjacent equal delta zero`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Push(12))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 窗口未满 1 条：单推时 score 等于窗口内唯一 |delta|（首样本为 0）。
    @Test
    fun `ab16 window single entry score equals delta`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        assertEquals(1, host.snapshot()["windowCount"])
        assertEquals(host.snapshot()["deltaMilli"], host.snapshot()["scoreMilli"])
    }

    // 窗口未满 2 条：24 → 0，delta 10000，score = (0+10000)/2 = 5000。
    @Test
    fun `ab16 window two entries average`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["deltaMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 满 3 条后挤掉最旧：0,24,12,18，末步窗口 [10000,5000,2500]，score 5833。
    @Test
    fun `ab16 full window evicts oldest`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(0))
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Push(18))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["deltaMilli"])
        assertEquals(5833, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // Reset 清 prev 与窗口：三步后 Reset，再推 24 视同首样本，delta 0、窗口 1 条。
    @Test
    fun `ab16 reset clears prev and window`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Push(18))
        host.dispatch(BeadJitterEvent.Reset)
        host.dispatch(BeadJitterEvent.Push(24))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["deltaMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // Reset 复原模型：置高后 Reset，回到全零初始态，窗口计数 0。
    @Test
    fun `ab16 reset restores empty model`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Reset)
        assertEquals(BeadJitterModel(), host.state())
        assertEquals(0, host.snapshot()["windowCount"])
    }

    // 钳制上界：200 钳到 24，样本按钳后值 10000，clampCount +1。
    @Test
    fun `ab16 clamp upper bound`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(200))
        assertEquals(24, host.state().bead)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制下界：-7 钳到 0，样本 0，clampCount +1。
    @Test
    fun `ab16 clamp lower bound`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(-7))
        assertEquals(0, host.state().bead)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制累计：连续两次越界各计一次，终态落在下界 0，样本按钳后值。
    @Test
    fun `ab16 clamp count accumulates and uses clamped value`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(200))
        host.dispatch(BeadJitterEvent.Push(-200))
        assertEquals(2, host.statsSnapshot()["beadClampCount"])
        assertEquals(0, host.state().bead)
        assertEquals(0, host.snapshot()["sampleMilli"])
    }

    // 不变式：只推 Push 时，eventTotal == successCount。
    @Test
    fun `ab16 invariant event total equals success`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(12))
        host.dispatch(BeadJitterEvent.Push(18))
        assertEquals(host.statsSnapshot()["eventTotal"], host.statsSnapshot()["successCount"])
    }

    // 快照键序：sampleMilli、deltaMilli、scoreMilli、windowCount。
    @Test
    fun `ab16 snapshot key order`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(6))
        assertEquals(
            listOf("sampleMilli", "deltaMilli", "scoreMilli", "windowCount"),
            host.snapshot().keys.toList(),
        )
    }

    // 连续多事件终态：24,6,12 → bead 12，sample 5000，delta 2500，score 3333。
    @Test
    fun `ab16 multi event final state`() {
        val host = BeadJitterHost()
        host.dispatch(BeadJitterEvent.Push(24))
        host.dispatch(BeadJitterEvent.Push(6))
        host.dispatch(BeadJitterEvent.Push(12))
        assertEquals(12, host.state().bead)
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["deltaMilli"])
        assertEquals(3333, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }
}
