package io.legado.app.core.host.sourcehealth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourcehealth 健康度打分纯 JVM 单测。
 *
 * 判据回源派单：成功 / 失败次数折算成功率，最近失败时刻做新鲜度衰减，
 * 输出 0..100 整数分与五级；非法次数剔除；四态显式。断言取具体分数与等级。
 */
class SourcehealthHostTest {

    private val hour: Long = 3_600_000L
    private val nowMs: Long = 1_000_000_000_000L
    private val oldFail: Long = nowMs - 100L * hour

    private fun record(id: String, success: Int, failure: Int, lastFailAt: Long) =
        HealthRecord(id, success, failure, lastFailAt)

    private fun hostWith(records: List<HealthRecord>): HealthResult {
        val host = SourcehealthHost()
        return host.accept(HealthEvent.DataReady(records, nowMs))
    }

    private fun ordered(result: HealthResult): List<RankedHealth> = when (result.state) {
        is HealthHostState.Ready -> result.state.ordered
        is HealthHostState.Degraded -> result.state.ordered
        is HealthHostState.Empty -> result.state.ordered
        is HealthHostState.Failed -> error("回执不应为 Failed：${result.state}")
    }

    private fun byId(result: HealthResult, id: String): RankedHealth =
        ordered(result).first { it.id == id }

    // 判据 1 · 全部成功：满分 100，等级 Excellent。
    @Test
    fun `all success scores perfect excellent`() {
        val result = hostWith(listOf(record("a", success = 8, failure = 0, lastFailAt = 0)))
        val top = ordered(result).first()
        assertEquals(100, top.score)
        assertEquals(HealthGrade.Excellent, top.grade)
        assertEquals(0, top.penalty)
    }

    // 判据 1 · 全部失败：零分，等级 Broken。
    @Test
    fun `all failure scores zero broken`() {
        val result = hostWith(listOf(record("a", success = 0, failure = 5, lastFailAt = oldFail)))
        assertEquals(0, ordered(result).first().score)
        assertEquals(HealthGrade.Broken, ordered(result).first().grade)
    }

    // 判据 1 · 混合成败且失败久远：成功率 75，新鲜度扣减归零。
    @Test
    fun `mixed ratio with old failure keeps share`() {
        val result = hostWith(listOf(record("a", success = 3, failure = 1, lastFailAt = oldFail)))
        val entry = byId(result, "a")
        assertEquals(75, entry.successShare)
        assertEquals(0, entry.penalty)
        assertEquals(75, entry.score)
        assertEquals(HealthGrade.Good, entry.grade)
    }

    // 判据 2 · 最近失败扣减：刚失败扣 30，90 分基数落到 60。
    @Test
    fun `recent failure applies full penalty`() {
        val result = hostWith(listOf(record("a", success = 9, failure = 1, lastFailAt = nowMs)))
        val entry = byId(result, "a")
        assertEquals(30, entry.penalty)
        assertEquals(60, entry.score)
        assertEquals(HealthGrade.Fair, entry.grade)
    }

    // 判据 2 · 失败随时间衰减：同一记录失败在 100 小时前，扣减归零回到 90。
    @Test
    fun `old failure decays penalty to zero`() {
        val result = hostWith(listOf(record("a", success = 9, failure = 1, lastFailAt = oldFail)))
        assertEquals(90, byId(result, "a").score)
        assertEquals(HealthGrade.Excellent, byId(result, "a").grade)
    }

    // 判据 3 · 无失败时不产生新鲜度扣减，哪怕失败时刻很早。
    @Test
    fun `no failure means zero penalty`() {
        val result = hostWith(listOf(record("a", success = 5, failure = 0, lastFailAt = 1L)))
        assertEquals(0, byId(result, "a").penalty)
        assertEquals(100, byId(result, "a").score)
    }

    // 判据 3 · 失败时刻晚于 nowMs 按当前时刻钳制，年龄记 0。
    @Test
    fun `future fail timestamp clamps age to zero`() {
        val result = hostWith(
            listOf(record("a", success = 9, failure = 1, lastFailAt = nowMs + 5_000L)),
        )
        assertEquals(30, byId(result, "a").penalty)
        assertEquals(60, byId(result, "a").score)
    }

    // 判据 4 · 成功 / 失败次数为负记非法条目，剔除并计入 invalid。
    @Test
    fun `negative counts are invalid and dropped`() {
        val result = hostWith(
            listOf(
                record("bad", success = -1, failure = 2, lastFailAt = oldFail),
                record("ok", success = 4, failure = 1, lastFailAt = oldFail),
            ),
        )
        assertEquals(listOf("ok"), ordered(result).map { it.id })
        val degraded = result.state as HealthHostState.Degraded
        assertEquals(1, degraded.invalid)
    }

    // 判据 5 · 等级阈值边界：85 / 70 / 50 / 30 / 29 分别落五级。
    @Test
    fun `grade boundaries map to five levels`() {
        val records = listOf(
            record("g85", 17, 3, oldFail),
            record("g70", 7, 3, oldFail),
            record("g50", 1, 1, oldFail),
            record("g30", 3, 7, oldFail),
            record("g29", 29, 71, oldFail),
        )
        val result = hostWith(records)
        assertEquals(HealthGrade.Excellent, byId(result, "g85").grade)
        assertEquals(HealthGrade.Good, byId(result, "g70").grade)
        assertEquals(HealthGrade.Fair, byId(result, "g50").grade)
        assertEquals(HealthGrade.Poor, byId(result, "g30").grade)
        assertEquals(HealthGrade.Broken, byId(result, "g29").grade)
    }

    // 判据 6 · 空列表进入 Empty 态。
    @Test
    fun `empty list yields empty state`() {
        val result = hostWith(emptyList())
        assertTrue(result.state is HealthHostState.Empty)
        assertTrue(ordered(result).isEmpty())
    }

    // 判据 6 · DataMissing 进入 Failed 态；后续 Refresh 被驳回。
    @Test
    fun `failed state guards later events`() {
        val host = SourcehealthHost()
        host.accept(HealthEvent.DataMissing("健康度数据缺失"))
        val guarded = host.accept(HealthEvent.Refresh(emptyList(), nowMs))
        assertTrue(guarded.state is HealthHostState.Failed)
        assertEquals("健康度数据缺失", (guarded.state as HealthHostState.Failed).reason)
        assertEquals(HealthMark.INVALID, guarded.mark)
        assertTrue(host.stats().rejected >= 1)
    }

    // 判据 1 · 名次按分数降序，等值再按标识码点升序。
    @Test
    fun `ranking descends by score`() {
        val records = listOf(
            record("low", success = 2, failure = 8, lastFailAt = oldFail),
            record("high", success = 8, failure = 2, lastFailAt = oldFail),
        )
        val result = hostWith(records)
        assertEquals(listOf("high", "low"), ordered(result).map { it.id })
        assertEquals(80, byId(result, "high").score)
        assertEquals(20, byId(result, "low").score)
    }

    // 对账：Empty 基线与实测快照不同对象；快照键名固定。
    @Test
    fun `stats baseline distinct and snapshot keys fixed`() {
        val host = SourcehealthHost()
        host.accept(
            HealthEvent.DataReady(
                listOf(
                    record("a", success = 8, failure = 0, lastFailAt = 0),
                    record("b", success = 0, failure = 3, lastFailAt = oldFail),
                ),
                nowMs,
            ),
        )
        assertFalse(SourcehealthStats.Empty === host.stats())
        assertEquals(0, SourcehealthStats.Empty.snapshot()["invalid"])
        assertEquals(1, host.stats().broken.toInt())
        assertEquals(setOf("events", "rejected", "invalid", "degraded", "broken"), host.stats().snapshot().keys)
    }
}
