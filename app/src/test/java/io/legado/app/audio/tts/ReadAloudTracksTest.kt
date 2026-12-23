package io.legado.app.audio.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [ReadAloudTrackSet] 多轨模型纯 JVM 验收。 */
class ReadAloudTracksTest {

    private fun track(kind: ReadAloudTrackKind, text: String, start: Int = 0) =
        ReadAloudTrack(kind, text, start, start + text.length)

    @Test
    fun `三轨正常建集，默认原文轨激活`() {
        val set = ReadAloudTrackSet.create(
            "ch-1",
            listOf(
                track(ReadAloudTrackKind.ORIGINAL, "原文"),
                track(ReadAloudTrackKind.TRANSLATION, "译文"),
                track(ReadAloudTrackKind.NOTE, "注释"),
            ),
        ).getOrThrow()
        assertEquals(3, set.tracks.size)
        assertEquals(ReadAloudTrackKind.ORIGINAL, set.activeTrack()!!.kind)
        assertNull(set.overflowHint)
        assertEquals(0, set.overflow)
    }

    @Test
    fun `轨类重复与空列表被拒绝`() {
        val dup = ReadAloudTrackSet.create(
            "ch-1",
            listOf(
                track(ReadAloudTrackKind.ORIGINAL, "原文一"),
                track(ReadAloudTrackKind.ORIGINAL, "原文二"),
            ),
        )
        assertTrue(dup.isFailure)
        assertTrue(ReadAloudTrackSet.create("ch-1", emptyList()).isFailure)
        assertTrue(ReadAloudTrackSet.create("  ", listOf(track(ReadAloudTrackKind.NOTE, "注"))).isFailure)
    }

    @Test
    fun `超上限截断并给出提示`() {
        val set = ReadAloudTrackSet.create(
            "ch-1",
            listOf(
                track(ReadAloudTrackKind.ORIGINAL, "原文"),
                track(ReadAloudTrackKind.TRANSLATION, "译文"),
                track(ReadAloudTrackKind.NOTE, "注释"),
            ),
            maxTracks = 2,
        ).getOrThrow()
        assertEquals(2, set.tracks.size)
        assertEquals(1, set.overflow)
        assertEquals("最多朗读 2 条轨（原文 / 译文 / 注释），其余 1 条暂不朗读", set.overflowHint)
    }

    @Test
    fun `切换轨越界拒绝`() {
        val set = ReadAloudTrackSet.create(
            "ch-1",
            listOf(
                track(ReadAloudTrackKind.ORIGINAL, "原文"),
                track(ReadAloudTrackKind.TRANSLATION, "译文"),
            ),
        ).getOrThrow()
        assertTrue(set.select(1))
        assertEquals(ReadAloudTrackKind.TRANSLATION, set.activeTrack()!!.kind)
        assertFalse(set.select(2))
        assertFalse(set.select(-1))
    }

    @Test
    fun `轨类展示名`() {
        assertEquals("原文", track(ReadAloudTrackKind.ORIGINAL, "x").label)
        assertEquals("译文", track(ReadAloudTrackKind.TRANSLATION, "x").label)
        assertEquals("注释", track(ReadAloudTrackKind.NOTE, "x").label)
    }
}
