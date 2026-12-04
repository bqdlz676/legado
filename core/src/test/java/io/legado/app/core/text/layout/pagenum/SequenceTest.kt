package io.legado.app.core.text.layout.pagenum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页码段推进单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧RESTART 每卷重起 / CONTINUE 全书连号；⑨空段表标 empty 返空表；
 * ⑩startAt ≤0 钳 1 标 clamped、重叠卷号跳过标 skipped。
 */
class SequenceTest {

    @Test
    fun `RESTART 模式每卷从 startAt 重起`() {
        val segments = listOf(
            Segment(volume = 1, style = Style.HAN, startAt = 1, restartPerVolume = true, pageCount = 3),
            Segment(volume = 2, style = Style.HAN, startAt = 1, restartPerVolume = true, pageCount = 3),
        )

        val seq = Sequence.sequence(segments, SequenceMode.RESTART)

        assertEquals(listOf(1, 2, 3), seq.entries.filter { it.volume == 1 }.map { it.pageNo })
        assertEquals(listOf(1, 2, 3), seq.entries.filter { it.volume == 2 }.map { it.pageNo })
        assertEquals(2, seq.restartedSegmentCount)
    }

    @Test
    fun `CONTINUE 模式全书连号`() {
        val segments = listOf(
            Segment(volume = 1, style = Style.ARABIC, startAt = 1, restartPerVolume = false, pageCount = 3),
            Segment(volume = 2, style = Style.ARABIC, startAt = 1, restartPerVolume = false, pageCount = 3),
        )

        val seq = Sequence.sequence(segments, SequenceMode.CONTINUE)

        assertEquals(listOf(1, 2, 3, 4, 5, 6), seq.entries.map { it.pageNo })
        assertEquals(0, seq.restartedSegmentCount)
    }

    @Test
    fun `CONTINUE 下段级 restartPerVolume 仍重起`() {
        val segments = listOf(
            Segment(volume = 1, style = Style.ARABIC, startAt = 1, restartPerVolume = false, pageCount = 3),
            Segment(volume = 2, style = Style.ARABIC, startAt = 1, restartPerVolume = true, pageCount = 2),
        )

        val seq = Sequence.sequence(segments, SequenceMode.CONTINUE)

        assertEquals(listOf(1, 2, 3), seq.entries.filter { it.volume == 1 }.map { it.pageNo })
        assertEquals(listOf(1, 2), seq.entries.filter { it.volume == 2 }.map { it.pageNo })
        assertEquals(1, seq.restartedSegmentCount)
    }

    @Test
    fun `空段表标 empty 返空表`() {
        val seq = Sequence.sequence(emptyList(), SequenceMode.RESTART)

        assertTrue(seq.empty)
        assertTrue(seq.entries.isEmpty())
        assertEquals(0, seq.clampedCount)
        assertEquals(0, seq.skippedCount)
    }

    @Test
    fun `startAt 小于等于零钳 1 标 clamped`() {
        val segments = listOf(
            Segment(volume = 1, style = Style.ARABIC, startAt = 0, restartPerVolume = true, pageCount = 2),
            Segment(volume = 2, style = Style.ARABIC, startAt = -3, restartPerVolume = true, pageCount = 2),
        )

        val seq = Sequence.sequence(segments, SequenceMode.RESTART)

        assertEquals(listOf(1, 2), seq.entries.filter { it.volume == 1 }.map { it.pageNo })
        assertEquals(listOf(1, 2), seq.entries.filter { it.volume == 2 }.map { it.pageNo })
        assertEquals(2, seq.clampedCount)
    }

    @Test
    fun `重叠卷号跳过标 skipped`() {
        val segments = listOf(
            Segment(volume = 1, style = Style.ARABIC, startAt = 1, restartPerVolume = true, pageCount = 2),
            Segment(volume = 1, style = Style.ARABIC, startAt = 1, restartPerVolume = true, pageCount = 2),
            Segment(volume = 2, style = Style.ARABIC, startAt = 1, restartPerVolume = true, pageCount = 2),
        )

        val seq = Sequence.sequence(segments, SequenceMode.RESTART)

        assertEquals(1, seq.skippedCount)
        assertEquals(4, seq.entries.size)
        assertEquals(listOf(1, 2), seq.entries.filter { it.volume == 1 }.map { it.pageNo })
        assertEquals(listOf(1, 2), seq.entries.filter { it.volume == 2 }.map { it.pageNo })
    }
}
