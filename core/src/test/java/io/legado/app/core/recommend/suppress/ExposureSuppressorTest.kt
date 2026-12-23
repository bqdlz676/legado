package io.legado.app.core.recommend.suppress

import io.legado.app.core.recommend.suppress.ExposureSuppressor.SuppressionDecision
import io.legado.app.core.recommend.suppress.ExposureSuppressor.SuppressionPolicy
import io.legado.app.core.recommend.suppress.ExposureSuppressor.SuppressionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExposureSuppressor] 抑制决策纯函数单测（纯 JVM，只用 org.junit）。断言落到决策分支与理由码；
 * 覆盖屏蔽 / 已读 / 在读 / 保留四态、冷却窗口边界、曝光登记不可变、零窗口不冷却、近期曝光降权档。
 */
class ExposureSuppressorTest {

    private val now: Long = 1_700_000_000_000L

    private fun state(
        blocked: Set<String> = emptySet(),
        reading: Set<String> = emptySet(),
        finished: Set<String> = emptySet(),
        exposures: Map<String, Long> = emptyMap(),
    ) = SuppressionState(blocked, reading, finished, exposures)

    @Test
    fun `屏蔽与已读剔除在读降权干净条目保留`() {
        // 红点：抑制分支落错（屏蔽被降权 / 在读被剔除），本用例决策断言会红。
        val s = state(blocked = setOf("blk"), reading = setOf("rd"), finished = setOf("fin"))
        assertEquals(SuppressionDecision.Exclude(ExposureSuppressor.SuppressReason.BLOCKED),
            ExposureSuppressor.decide("blk", s, SuppressionPolicy(), now))
        assertEquals(SuppressionDecision.Exclude(ExposureSuppressor.SuppressReason.FINISHED),
            ExposureSuppressor.decide("fin", s, SuppressionPolicy(), now))
        assertEquals(SuppressionDecision.Downrank(ExposureSuppressor.SuppressReason.READING),
            ExposureSuppressor.decide("rd", s, SuppressionPolicy(), now))
        assertEquals(SuppressionDecision.Keep,
            ExposureSuppressor.decide("fresh", s, SuppressionPolicy(), now))
    }

    @Test
    fun `冷却窗口边界恰好等于窗口释放差一毫秒仍抑制`() {
        // 红点：边界把等于窗口也判冷却，或差一毫秒误放行，本用例双侧断言会红。
        val s = state(exposures = mapOf("old" to now - 1_000L, "recent" to now - 999L))
        assertEquals(SuppressionDecision.Keep,
            ExposureSuppressor.decide("old", s, SuppressionPolicy(cooldownMs = 1_000L), now))
        assertEquals(SuppressionDecision.Exclude(ExposureSuppressor.SuppressReason.RECENTLY_EXPOSED),
            ExposureSuppressor.decide("recent", s, SuppressionPolicy(cooldownMs = 1_000L), now))
    }

    @Test
    fun `曝光登记返回新快照不改原状态零窗口不冷却`() {
        // 红点：登记就地改表，或零窗口仍拦近期曝光，本用例快照与决策断言会红。
        val base = SuppressionState.EMPTY
        val after = ExposureSuppressor.recordExposure(base, "x", now)
        assertTrue(base.exposures.isEmpty())
        assertEquals(mapOf("x" to now), after.exposures)

        val noCooldown = ExposureSuppressor.decide("x", after, SuppressionPolicy(cooldownMs = 0L), now)
        assertEquals(SuppressionDecision.Keep, noCooldown)
    }

    @Test
    fun `近期曝光降权档命中时保留条目但记降权理由`() {
        // 红点：降权档被当成剔除，本用例决策类型断言会红。
        val s = state(exposures = mapOf("x" to now - 500L))
        val decision = ExposureSuppressor.decide(
            "x", s, SuppressionPolicy(cooldownMs = 1_000L, downrankRecent = true), now,
        )
        assertEquals(SuppressionDecision.Downrank(ExposureSuppressor.SuppressReason.RECENTLY_EXPOSED), decision)
    }
}
