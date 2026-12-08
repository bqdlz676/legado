package io.legado.app.core.text.layout.dropcap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 下沉统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩统计与输入一致；附空入账全零、最窄宽为 null 不抛。
 */
class DropStatsTest {

    @Test
    fun `统计计数与输入标记一致`() {
        val specA = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 20f)
        val placeA = DropPlacement('春', 0f, 20f, 60f, squeezedChars = 3, void = false)
        val aroundA = listOf(
            AroundResult(0, narrowed = true, startX = 20f, usableWidth = 80f, skipped = false),
            AroundResult(1, narrowed = true, startX = 20f, usableWidth = 70f, skipped = false),
            AroundResult(2, narrowed = false, startX = 0f, usableWidth = 100f, skipped = true),
        )

        val specB = DropSpec.of(bodySizePx = 20f, sinkLines = 0, columns = 0, lineHeightPx = 20f)
        val placeB = DropPlacement('山', 0f, 20f, 20f, squeezedChars = 5, void = true)
        val aroundB = listOf(
            AroundResult(0, narrowed = true, startX = 20f, usableWidth = 75f, skipped = false),
        )

        val stats = DropStats()
        stats.record(specA, placeA, aroundA)
        stats.record(specB, placeB, aroundB)
        val snapshot = stats.snapshot()

        assertEquals(2, snapshot.instances)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.skippedCount)
        assertEquals(1, snapshot.voidCount)
        assertEquals(3, snapshot.narrowedLineCount)
        val narrowestWidth = assertNotNull(snapshot.narrowestWidth)
        assertEquals(70f, narrowestWidth, 0.001f)
    }

    @Test
    fun `空入账统计全零最窄宽为 null`() {
        val snapshot = DropStats().snapshot()

        assertEquals(0, snapshot.instances)
        assertEquals(0, snapshot.clampedCount)
        assertEquals(0, snapshot.skippedCount)
        assertEquals(0, snapshot.voidCount)
        assertEquals(0, snapshot.narrowedLineCount)
        assertNull(snapshot.narrowestWidth)
    }
}
