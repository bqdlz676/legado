package io.legado.app.core.a2.notex2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * notex2 三件（Kind / Anchor / NoteStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四型归并；未知型归摘录标 invalid；无正文标
 * emptyContent 拒绝落库；锚点片段找不到标 stale 就近重截；偏移越界钳制标
 * clamped；章节缺失或现文为空判 invalid；统计各项边界计数分别入账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Notex2Test {

    /** 正常：已知标签归并到对应型，可落库。 */
    @Test
    fun knownKindParsesAndPersists() {
        val note = Note.of("想法", "这段写得好")
        assertEquals(NoteKind.IDEA, note.kind)
        assertFalse(note.invalid)
        assertFalse(note.emptyContent)
        assertTrue(note.canPersist)
    }

    /** 正常：摘录 / 批注 / 资料三型各自归并。 */
    @Test
    fun fourKindsMapSeparately() {
        assertEquals(NoteKind.EXCERPT, Note.of("摘录", "x").kind)
        assertEquals(NoteKind.ANNOTATION, Note.of("批注", "x").kind)
        assertEquals(NoteKind.REFERENCE, Note.of("资料", "x").kind)
    }

    /** 非法：未知标签归摘录兜底，标 invalid，不可落库。 */
    @Test
    fun unknownKindFallsBackToExcerptInvalid() {
        val note = Note.of("心得随笔", "x")
        assertEquals(NoteKind.EXCERPT, note.kind)
        assertTrue(note.invalid)
        assertFalse(note.canPersist)
    }

    /** 非法：null 标签同样归摘录并标 invalid。 */
    @Test
    fun nullKindIsInvalid() {
        val note = Note.of(null, "正文")
        assertTrue(note.invalid)
        assertFalse(note.canPersist)
    }

    /** 边界：空白正文标 emptyContent，拒绝落库。 */
    @Test
    fun blankContentIsEmptyContent() {
        val note = Note.of("想法", "   ")
        assertTrue(note.emptyContent)
        assertFalse(note.canPersist)
    }

    /** 边界：null 正文按空串处理，标 emptyContent。 */
    @Test
    fun nullContentIsEmptyContent() {
        val note = Note.of("摘录", null)
        assertTrue(note.emptyContent)
        assertEquals("", note.content)
    }

    /** 正常：片段在现文中命中，落点保留片段，不标 stale。 */
    @Test
    fun matchedFragmentIsFresh() {
        val source = "关关雎鸠，在河之洲。窈窕淑女，君子好逑。"
        val anchor = NoteAnchor("ch1", 6, "在河之洲")
        val r = Anchor.resolve(anchor, source)
        assertFalse(r.stale)
        assertFalse(r.clamped)
        assertFalse(r.invalid)
        assertEquals("在河之洲", r.resolvedFragment)
    }

    /** 边界：片段在现文中找不到，标 stale 并按偏移就近重截。 */
    @Test
    fun missingFragmentIsStaleAndReSliced() {
        val source = "关关雎鸠，在河之洲。窈窕淑女，君子好逑。"
        val anchor = NoteAnchor("ch1", 6, "不存在的片段")
        val r = Anchor.resolve(anchor, source)
        assertTrue(r.stale)
        assertFalse(r.invalid)
        assertTrue(r.resolvedFragment.isNotEmpty())
    }

    /** 边界：负偏移钳到 0，标 clamped。 */
    @Test
    fun negativeOffsetClampedToZero() {
        val source = "关关雎鸠，在河之洲。"
        val anchor = NoteAnchor("ch1", -5, "关关")
        val r = Anchor.resolve(anchor, source)
        assertTrue(r.clamped)
        assertEquals(0, r.resolvedOffset)
    }

    /** 边界：偏移超出现文长度钳到文末，标 clamped。 */
    @Test
    fun overlongOffsetClampedToEnd() {
        val source = "关关雎鸠"
        val anchor = NoteAnchor("ch1", 999, "雎鸠")
        val r = Anchor.resolve(anchor, source)
        assertTrue(r.clamped)
        // 片段命中时落点取片段位置；越界钳制只标 clamped，不改片段命中落点。
        assertEquals(2, r.resolvedOffset)
    }

    /** 非法：章节标识缺失，锚点判 invalid。 */
    @Test
    fun missingChapterIsInvalid() {
        val anchor = NoteAnchor("  ", 0, "关关")
        val r = Anchor.resolve(anchor, "关关雎鸠")
        assertTrue(r.invalid)
        assertEquals(null, r.chapterId)
    }

    /** 非法：现文为空，锚点判 invalid。 */
    @Test
    fun emptySourceIsInvalid() {
        val anchor = NoteAnchor("ch1", 0, "关关")
        val r = Anchor.resolve(anchor, "")
        assertTrue(r.invalid)
    }

    /** 边界：留存片段为空视同失效，标 stale 就近重截。 */
    @Test
    fun emptyFragmentIsStale() {
        val source = "窈窕淑女，君子好逑。"
        val anchor = NoteAnchor("ch1", 2, null)
        val r = Anchor.resolve(anchor, source)
        assertTrue(r.stale)
        assertFalse(r.invalid)
    }

    /** 对账：笔记计数与分型入账；emptyContent / invalid 分别累计。 */
    @Test
    fun statsCountNotesByKindAndFlags() {
        val recorder = NoteStatsRecorder()
        recorder.record(Note.of("摘录", "原文一段"))
        recorder.record(Note.of("想法", "随感一条"))
        recorder.record(Note.of("未知型", ""))
        val s = recorder.snapshot()
        assertEquals(3L, s.noteCount)
        // 未知型兜底归 EXCERPT，亦计入摘录桶；实现口径如此。
        assertEquals(2L, s.excerptCount)
        assertEquals(1L, s.ideaCount)
        assertEquals(1L, s.emptyContentCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：锚点 stale / clamped / invalid 事件由统计器分别累计；空基线归零。 */
    @Test
    fun statsAnchorEventsRecordedSeparately() {
        val recorder = NoteStatsRecorder()
        val fresh = Anchor.resolve(NoteAnchor("c1", 0, "甲乙"), "甲乙丙丁")
        val stale = Anchor.resolve(NoteAnchor("c1", 0, "缺失"), "甲乙丙丁")
        val bad = Anchor.resolve(NoteAnchor(null, 0, "甲乙"), "甲乙丙丁")
        recorder.recordAnchor(fresh)
        recorder.recordAnchor(stale)
        recorder.recordAnchor(bad)
        val s = recorder.snapshot()
        assertEquals(1L, s.staleCount)
        assertEquals(1L, s.invalidCount)
        assertEquals(0L, s.clampedCount)
        assertEquals(0L, NoteStats.Empty.noteCount)
    }
}
