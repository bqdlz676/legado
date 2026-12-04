package io.legado.app.core.text.layout.ladder2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 阶梯统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖⑪统计口径与输入一致；附空入账全零、平均间距为 0 不抛。
 */
class LadderStatsTest {

    @Test
    fun `统计口径与输入一致`() {
        val levelA = Level.of(0, -1f, -1, -1) // invalid / assumed / clamped；keep 归 0
        val levelB = Level.of(2, 1.3f, 2, 1)
        val ladder = Ladder.ladder(listOf(levelA, levelB))

        val jump = JumpReport.jump(listOf(1, 3, 2))
        val jumpEmpty = JumpReport.jump(emptyList())

        val headingPush = Level.of(2, 1.3f, 2, 2)
        val keepPush = KeepDecision.keep(headingPush, 1)   // PUSH_NEXT
        val keepFresh = KeepDecision.keep(headingPush, 0)  // FRESH_PAGE
        val keepNo = KeepDecision.keep(Level.of(3, 1.1f, 1, 0), 1) // NO_KEEP

        val stats = LadderStats()
        stats.recordLevel(levelA)
        stats.recordLevel(levelB)
        stats.recordLadder(ladder)
        stats.recordJump(jump)
        stats.recordJump(jumpEmpty)
        stats.recordKeep(keepPush)
        stats.recordKeep(keepFresh)
        stats.recordKeep(keepNo)
        val snapshot = stats.snapshot()

        assertEquals(2, snapshot.levelCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.assumedCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(0, snapshot.forcedCount)
        assertEquals(1, snapshot.invertedCount)
        assertEquals(0, snapshot.tooSmallCount)
        assertEquals(1, snapshot.skippedCount)
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.pushNextCount)
        assertEquals(1, snapshot.freshPageCount)
        assertEquals(1, snapshot.noKeepCount)
        assertEquals(2, snapshot.maxDepth)
        assertEquals(1.0, snapshot.avgGapBeforeLines, 0.001)
        assertEquals(1, snapshot.pushedCount)
    }

    @Test
    fun `空入账全零且平均间距为 0`() {
        val snapshot = LadderStats().snapshot()
        assertEquals(0, snapshot.levelCount)
        assertEquals(0, snapshot.invalidCount)
        assertEquals(0, snapshot.assumedCount)
        assertEquals(0, snapshot.clampedCount)
        assertEquals(0, snapshot.forcedCount)
        assertEquals(0, snapshot.invertedCount)
        assertEquals(0, snapshot.tooSmallCount)
        assertEquals(0, snapshot.skippedCount)
        assertEquals(0, snapshot.emptyCount)
        assertEquals(0, snapshot.pushNextCount)
        assertEquals(0, snapshot.freshPageCount)
        assertEquals(0, snapshot.noKeepCount)
        assertEquals(0, snapshot.maxDepth)
        assertEquals(0.0, snapshot.avgGapBeforeLines, 0.001)
        assertEquals(0, snapshot.pushedCount)
    }
}
