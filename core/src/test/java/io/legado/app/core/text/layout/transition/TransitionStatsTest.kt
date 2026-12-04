package io.legado.app.core.text.layout.transition

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 转场统计单测：单次快照口径、汇总累加、空序列归零。纯 JVM 夹具。
 */
class TransitionStatsTest {

    // 单次快照：标记与各段时长、最终字号、截字数与输入一致。
    @Test
    fun `record snapshots flags and stage durations`() {
        val spec = TransitionSpec.default()
        val placement = TitlePlace.place("第一章", 300f, 600f, 30f)
        val stats = TransitionStats.record(spec, placement)

        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.shrunkCount)
        assertEquals(0, stats.truncatedCount)
        assertEquals(spec.totalMs, stats.totalMs)
        assertEquals(spec.effectiveFadeInMs, stats.fadeInMs)
        assertEquals(spec.effectiveHoldMs, stats.holdMs)
        assertEquals(spec.effectiveFadeOutMs, stats.fadeOutMs)
        assertEquals(30f, stats.finalCharSizePx, 1e-6f)
        assertEquals(0, stats.truncatedChars)
    }

    // 汇总：计数 / 时长 / 截字数累加，最终字号取末次记录。
    @Test
    fun `aggregate sums counts and keeps last size`() {
        val specBad = TransitionSpec(0L, 0L, 0L, Easing.LINEAR)
        val short = TitlePlace.place("章", 300f, 600f, 30f)
        val over = TitlePlace.place("章".repeat(20), 300f, 80f, 30f)

        val a = TransitionStats.record(specBad, short)
        val b = TransitionStats.record(TransitionSpec.default(), over)
        val merged = TransitionStats.aggregate(listOf(a, b))

        assertEquals(1, merged.invalidCount)
        assertEquals(1, merged.truncatedCount)
        assertEquals(12, merged.truncatedChars)
        assertEquals(b.finalCharSizePx, merged.finalCharSizePx, 1e-6f)
        assertEquals(a.totalMs + b.totalMs, merged.totalMs)
    }

    // 空序列汇总回 Empty，不除零。
    @Test
    fun `empty aggregate is Empty`() {
        assertEquals(TransitionStats.Empty, TransitionStats.aggregate(emptyList()))
    }
}
