package io.legado.app.core.text.layout.ladder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 阶梯统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致；附空入账全零、最小档差为 null 不抛。
 */
class LadderStatsTest {

    @Test
    fun `各档计数与七类标记次数同输入一致`() {
        val specA = LadderSpec.ladder(baseSizePx = 16f, sizeStepPx = 1f, gapStepPx = 8f, ruleStepPx = 1f)
        val resolutionA = HeadingLevel.depthOf(0) // clamped，回落 VOLUME
        val skipA = SkipLevel.resolve(HeadingLevel.SECTION, HeadingLevel.VOLUME)
        val decisionA = KeepTogether.keep(
            headingHeightPx = 40f,
            linesAvailable = 3,
            decorHeightPx = 10f,
            lineHeightPx = 20f,
            pageHeightPx = 200f,
        )

        val specB = LadderSpec.ladder(baseSizePx = 16f, sizeStepPx = 4f, gapStepPx = 8f, ruleStepPx = 1f)
        val resolutionB = HeadingLevel.decode("preface") // invalid，回落 SECTION
        val decisionB = KeepTogether.keep(
            headingHeightPx = 220f,
            linesAvailable = 10,
            decorHeightPx = 6f,
            lineHeightPx = 20f,
            pageHeightPx = 200f,
        )

        val stats = LadderStats()
        stats.record(
            level = resolutionA.level,
            resolution = resolutionA,
            spec = specA,
            skip = skipA,
            decision = decisionA,
            decorHeightPx = 10f,
        )
        stats.record(
            level = resolutionB.level,
            resolution = resolutionB,
            spec = specB,
            decision = decisionB,
            decorHeightPx = 6f,
        )
        val snapshot = stats.snapshot()

        assertEquals(1, snapshot.byLevel[HeadingLevel.VOLUME])
        assertEquals(1, snapshot.byLevel[HeadingLevel.SECTION])
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.indistinctCount)
        assertEquals(2, snapshot.filledCount)
        assertEquals(1, snapshot.jumpedCount)
        assertEquals(1, snapshot.movedCount)
        assertEquals(1, snapshot.oversizeCount)
        val minTierGapPx = assertNotNull(snapshot.minTierGapPx)
        assertEquals(2f, minTierGapPx, 0.001f)
        assertEquals(16f, snapshot.totalDecorHeightPx, 0.001f)
    }

    @Test
    fun `空入账全零且最小档差为 null`() {
        val snapshot = LadderStats().snapshot()
        assertEquals(0, snapshot.clampedCount)
        assertEquals(0, snapshot.invalidCount)
        assertEquals(0, snapshot.indistinctCount)
        assertEquals(0, snapshot.filledCount)
        assertEquals(0, snapshot.jumpedCount)
        assertEquals(0, snapshot.movedCount)
        assertEquals(0, snapshot.oversizeCount)
        assertNull(snapshot.minTierGapPx)
        assertEquals(0f, snapshot.totalDecorHeightPx, 0.001f)
    }
}
