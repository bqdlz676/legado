package io.legado.app.core.host.flattensettle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FlattenSettleHost] 与 [FlattenSettleStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：可翻阈值三千毫秒含等号；剩余毫秒未达阈为阈值减已冷却；时刻非法判 Failed；汇总排除 Failed。
 */
class FlattenSettleHostTest {

    private val host = FlattenSettleHost()

    @Test
    fun `已冷却毫秒三千`() {
        assertEquals(3000L, host.cooledMsOf(4000L, 1000L))
    }

    @Test
    fun `达阈三千可翻`() {
        assertTrue(host.flippableOf(3000L))
    }

    @Test
    fun `差一毫两千九百九十九不可翻`() {
        assertFalse(host.flippableOf(2999L))
    }

    @Test
    fun `零冷却不可翻`() {
        assertFalse(host.flippableOf(0L))
    }

    @Test
    fun `冷却两千九百九十九剩余一毫`() {
        assertEquals(1L, host.remainMsOf(2999L))
    }

    @Test
    fun `达阈剩余毫秒零`() {
        assertEquals(0L, host.remainMsOf(3000L))
    }

    @Test
    fun `冷却一千剩余两千`() {
        assertEquals(2000L, host.remainMsOf(1000L))
    }

    @Test
    fun `开始时刻为零记 Empty`() {
        val m = host.judge(500L, 0L)
        assertEquals(FlattenSettleState.Empty, m.state)
    }

    @Test
    fun `冷却中未达阈记 Degraded`() {
        val m = host.judge(2000L, 1000L)
        assertEquals(FlattenSettleState.Degraded, m.state)
        assertFalse(m.flippable)
    }

    @Test
    fun `已达阈记 Ready`() {
        val m = host.judge(4000L, 1000L)
        assertEquals(FlattenSettleState.Ready, m.state)
        assertTrue(m.flippable)
    }

    @Test
    fun `达阈紧邻上侧仍可翻`() {
        // 3001 为阈值 3000 紧邻上侧第一值，`>=` 成立，可翻；剩余毫秒记 0。
        assertTrue(host.flippableOf(3001L))
        assertEquals(0L, host.remainMsOf(3001L))
    }

    @Test
    fun `开始时刻为零即便达阈仍记 Empty`() {
        // startMs==0 优先于达阈判定：cooled=3000 已达阈，仍落 Empty 而非 Ready。
        val m = host.judge(3000L, 0L)
        assertEquals(FlattenSettleState.Empty, m.state)
    }

    @Test
    fun `当前时刻为负判 Failed`() {
        val m = host.judge(-1L, 1000L)
        assertEquals(FlattenSettleState.Failed, m.state)
    }

    @Test
    fun `开始时刻为负判 Failed`() {
        val m = host.judge(1000L, -1L)
        assertEquals(FlattenSettleState.Failed, m.state)
    }

    @Test
    fun `当前早于开始判 Failed`() {
        val m = host.judge(1000L, 2000L)
        assertEquals(FlattenSettleState.Failed, m.state)
    }

    @Test
    fun `同一时刻冷却毫秒零`() {
        val m = host.judge(1000L, 1000L)
        assertEquals(0L, m.cooledMs)
        assertEquals(3000L, m.remainMs)
    }

    @Test
    fun `汇总分桶与可翻数`() {
        val models = listOf(
            host.judge(4000L, 1000L),
            host.judge(2000L, 1000L),
            host.judge(500L, 0L),
            host.judge(-1L, 0L),
        )
        val s = FlattenSettleStatsSnapshot.summarize(models)
        assertEquals(4, s.total)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.flippableCount)
    }

    @Test
    fun `汇总平均冷却与最大剩余`() {
        val models = listOf(
            host.judge(4000L, 1000L),
            host.judge(2000L, 1000L),
            host.judge(500L, 0L),
        )
        val s = FlattenSettleStatsSnapshot.summarize(models)
        assertEquals(1500L, s.averageCooledMs)
        // maxRemain 取非失败样本最大剩余：#2 剩 2000、#3(500,0) 剩 2500，取 2500
        assertEquals(2500L, s.maxRemainMs)
    }

    @Test
    fun `汇总空集归零`() {
        val s = FlattenSettleStatsSnapshot.summarize(emptyList<FlattenSettleModel>())
        assertEquals(0, s.total)
        assertEquals(0, s.flippableCount)
        assertEquals(0L, s.averageCooledMs)
        assertEquals(0L, s.maxRemainMs)
    }

    @Test
    fun `Failed 不计入平均冷却`() {
        val models = listOf(host.judge(1000L, 2000L))
        val s = FlattenSettleStatsSnapshot.summarize(models)
        assertEquals(0L, s.averageCooledMs)
        assertEquals(0L, s.maxRemainMs)
    }

    @Test
    fun `Empty 模型可翻为假剩余满阈`() {
        val m = host.judge(500L, 0L)
        assertFalse(m.flippable)
        // remain = 阈值3000 − 已冷却500 = 2500
        assertEquals(2500L, m.remainMs)
    }

    @Test
    fun `Degraded 剩余毫秒大于零`() {
        val m = host.judge(1500L, 1000L)
        assertTrue(m.remainMs > 0L)
        assertEquals(2500L, m.remainMs)
    }

    @Test
    fun `判定回带时刻同一时刻冷却零`() {
        val ready = host.judge(4000L, 1000L)
        assertEquals(4000L, ready.nowMs)
        assertEquals(1000L, ready.startMs)
        val same = host.judge(1000L, 1000L)
        assertEquals(0L, same.cooledMs)
        assertEquals(3000L, same.remainMs)
        assertEquals(FlattenSettleState.Degraded, same.state)
    }

    @Test
    fun `纯合法批均冷却与最大剩余`() {
        val models = listOf(
            host.judge(4000L, 1000L),
            host.judge(2000L, 1000L),
        )
        val s = FlattenSettleStatsSnapshot.summarize(models)
        assertEquals(2, s.total)
        assertEquals(2000L, s.averageCooledMs)
        assertEquals(2000L, s.maxRemainMs)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.degradedCount)
    }
}
