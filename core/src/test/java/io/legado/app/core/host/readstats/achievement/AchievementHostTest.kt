package io.legado.app.core.host.readstats.achievement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成就判定 Host 测试：逐档核对已达/未达，覆盖空进度、非法进度、极端值与确定性。
 * 为什么每个用例先断言结论类型再断言档位：归类错了，门槛比较再准也算漂移。
 */
class AchievementHostTest {

    private val host = AchievementHost()
    private val stats = AchievementStats()
    private val nowMs = 1_700_000_000_000L

    /** 已达初读：满 60 分钟解锁 NOVICE。 */
    @Test
    fun `解锁初读档`() {
        val result = host.evaluate(60L, 3, 2, nowMs)
        assertTrue(result is AchievementVerdict.TierUnlocked)
        assertEquals(AchievementTier.NOVICE, (result as AchievementVerdict.TierUnlocked).tier)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 已达熟读：400 分钟越过 300 档。 */
    @Test
    fun `解锁熟读档`() {
        val result = host.evaluate(400L, 20, 10, nowMs)
        assertTrue(result is AchievementVerdict.TierUnlocked)
        assertEquals(AchievementTier.FAMILIAR, (result as AchievementVerdict.TierUnlocked).tier)
    }

    /** 已达博览：3600 分钟顶档。 */
    @Test
    fun `解锁博览顶档`() {
        val result = host.evaluate(3_600L, 120, 60, nowMs)
        assertTrue(result is AchievementVerdict.TierUnlocked)
        assertEquals(AchievementTier.SCHOLAR, (result as AchievementVerdict.TierUnlocked).tier)
    }

    /** 未达第一档：30 分钟未到初读，给出剩余缺口。 */
    @Test
    fun `未达初读档`() {
        val result = host.evaluate(30L, 1, 0, nowMs)
        assertTrue(result is AchievementVerdict.TierNotReached)
        val notReached = result as AchievementVerdict.TierNotReached
        assertEquals(AchievementTier.NOVICE, notReached.nextTier)
        assertEquals(30L, notReached.remainingMinutes)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 空进度边界：分钟、章节、连续天数全零。 */
    @Test
    fun `空进度兜底`() {
        val result = host.evaluate(0L, 0, 0, nowMs)
        assertTrue(result is AchievementVerdict.EmptyProgress)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 非法进度边界：任一进度为负，归 InvalidProgress。 */
    @Test
    fun `非法进度兜底`() {
        val result = host.evaluate(0L, -1, 0, nowMs)
        assertTrue(result is AchievementVerdict.InvalidProgress)
        assertEquals(0L, host.remainingMinutesToNext(result))
        assertTrue(result.reason.isNotEmpty())
    }

    /** 章节有数但分钟为零：不算空进度，按未达档处理。 */
    @Test
    fun `章节有数分钟为零按未达`() {
        val result = host.evaluate(0L, 2, 0, nowMs)
        assertTrue(result is AchievementVerdict.TierNotReached)
    }

    /** 极端数值：超大正值顶档解锁，不崩。 */
    @Test
    fun `极端入参不抛异常`() {
        val huge = host.evaluate(Long.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE, nowMs)
        assertTrue(huge is AchievementVerdict.TierUnlocked)
        assertEquals(AchievementTier.SCHOLAR, (huge as AchievementVerdict.TierUnlocked).tier)
        val zero = host.evaluate(0L, 0, 0, nowMs)
        assertTrue(zero is AchievementVerdict.EmptyProgress)
    }

    /** 确定性：同一入参两次判定结果相等。 */
    @Test
    fun `重复判定结果一致`() {
        val first = host.evaluate(300L, 15, 7, nowMs)
        val second = host.evaluate(300L, 15, 7, nowMs)
        assertEquals(first, second)
    }

    /** 批次统计：解锁率与档位分布口径正确。 */
    @Test
    fun `批次汇总统计`() {
        val results = listOf(
            host.evaluate(400L, 20, 10, nowMs),
            host.evaluate(30L, 1, 0, nowMs),
            host.evaluate(0L, 0, 0, nowMs),
            host.evaluate(-1L, 0, 0, nowMs),
        )
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(1, summary.unlocked)
        assertEquals(1, summary.notReached)
        assertEquals(1, summary.empty)
        assertEquals(1, summary.invalid)
        assertEquals(0.25, summary.unlockedRate, 1e-9)
        assertEquals(1, stats.countTier(results, AchievementTier.FAMILIAR))
    }

    /** 空批次统计：零值兜底，不除零。 */
    @Test
    fun `空批次统计`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.unlockedRate, 1e-9)
        assertFalse(stats.hasAnyInvalid(emptyList()))
    }
}
