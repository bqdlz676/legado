package io.legado.app.core.audiobridge

import io.legado.app.core.audiobridge.resume.ResumeArchive
import io.legado.app.core.audiobridge.resume.ResumeMark
import io.legado.app.core.audiobridge.resume.ResumeVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ResumeArchive] 断点记忆单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：记忆落位、有效坐标原样恢复、失效逐级回退留痕、多书独立断点、
 * 同书覆盖、非法入参拒绝、空结构表兜底；每条用例标注改坏哪条会红。
 */
class ResumeTest {

    /** 夹具快捷构造断点；savedAtMs 默认 1000L。 */
    private fun mark(book: String, chapter: Int, sentence: Int, offset: Int = 0, at: Long = 1000L) =
        ResumeMark(book, chapter, sentence, offset, at)

    @Test
    fun `记忆成功落位并进入快照`() {
        // 红点：保存失败仍回成功，或快照查不到该书。
        val archive = ResumeArchive()
        val verdict = archive.remember(mark("b1", 0, 1))
        assertTrue(verdict is ResumeVerdict.Saved)
        assertEquals(1, archive.snapshot().size)
    }

    @Test
    fun `无断点恢复回空态不崩溃`() {
        // 红点：无断点抛异常，或返回悬空坐标。
        val archive = ResumeArchive()
        val verdict = archive.restore("b1", listOf(3, 4))
        assertTrue(verdict is ResumeVerdict.Empty)
        assertTrue((verdict as ResumeVerdict.Empty).reason.contains("尚无"))
    }

    @Test
    fun `有效坐标原样恢复`() {
        // 红点：有效坐标被误钳，或恢复支丢失原坐标。
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, 1))
        val verdict = archive.restore("b1", listOf(3, 4))
        assertTrue(verdict is ResumeVerdict.Restored)
        val restored = (verdict as ResumeVerdict.Restored).mark
        assertEquals(0, restored.chapterIndex)
        assertEquals(1, restored.sentenceIndex)
    }

    @Test
    fun `章号超出末章回退到末章并留痕`() {
        // 红点：章号越界抛异常，或回退到首章而非最近末章。
        val archive = ResumeArchive()
        archive.remember(mark("b1", 9, 0))
        val verdict = archive.restore("b1", listOf(3, 4))
        assertTrue(verdict is ResumeVerdict.Fallback)
        val fallback = (verdict as ResumeVerdict.Fallback).mark
        assertEquals(1, fallback.chapterIndex)
        assertTrue(verdict.reason.contains("末章"))
    }

    @Test
    fun `章号小于 0 回退到首章`() {
        val archive = ResumeArchive()
        archive.remember(mark("b1", -2, 0))
        val verdict = archive.restore("b1", listOf(3, 4)) as ResumeVerdict.Fallback
        assertEquals(0, verdict.mark.chapterIndex)
        assertTrue(verdict.reason.contains("首章"))
    }

    @Test
    fun `句号超出本章末句回退到末句`() {
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, 99))
        val verdict = archive.restore("b1", listOf(3, 4)) as ResumeVerdict.Fallback
        assertEquals(2, verdict.mark.sentenceIndex)
        assertTrue(verdict.reason.contains("末句"))
    }

    @Test
    fun `句号小于 0 回退到首句`() {
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, -1))
        val verdict = archive.restore("b1", listOf(3, 4)) as ResumeVerdict.Fallback
        assertEquals(0, verdict.mark.sentenceIndex)
        assertTrue(verdict.reason.contains("首句"))
    }

    @Test
    fun `句内偏移小于 0 回退到句首`() {
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, 1, offset = -5))
        val verdict = archive.restore("b1", listOf(3, 4)) as ResumeVerdict.Fallback
        assertEquals(0, verdict.mark.charOffset)
        assertTrue(verdict.reason.contains("句首"))
    }

    @Test
    fun `多书各自独立断点互不串位`() {
        // 红点：两书断点互相覆盖，恢复串到另一本书的坐标。
        val archive = ResumeArchive()
        archive.remember(mark("bookA", 0, 0))
        archive.remember(mark("bookB", 2, 2))
        assertEquals(2, archive.snapshot().size)
        val a = archive.restore("bookA", listOf(3, 3, 3)) as ResumeVerdict.Restored
        val b = archive.restore("bookB", listOf(3, 3, 3)) as ResumeVerdict.Restored
        assertEquals(0, a.mark.chapterIndex)
        assertEquals(2, b.mark.chapterIndex)
        assertEquals(2, b.mark.sentenceIndex)
    }

    @Test
    fun `同书再次记忆覆盖旧断点`() {
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, 0, at = 1000L))
        archive.remember(mark("b1", 1, 2, at = 2000L))
        val restored = (archive.restore("b1", listOf(3, 3)) as ResumeVerdict.Restored).mark
        assertEquals(1, restored.chapterIndex)
        assertEquals(2000L, restored.savedAtMs)
    }

    @Test
    fun `空书号判不可受理`() {
        val archive = ResumeArchive()
        assertTrue(archive.remember(mark("  ", 0, 0)) is ResumeVerdict.Rejected)
    }

    @Test
    fun `负保存时间戳判不可受理`() {
        val archive = ResumeArchive()
        assertTrue(archive.remember(mark("b1", 0, 0, at = -1L)) is ResumeVerdict.Rejected)
    }

    @Test
    fun `章节结构为空时原样回退并标注`() {
        // 红点：无结构表时崩，或假装核验通过标 Restored。
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, 1))
        val verdict = archive.restore("b1", emptyList())
        assertTrue(verdict is ResumeVerdict.Fallback)
        val fallback = verdict as ResumeVerdict.Fallback
        assertTrue(fallback.reason.contains("结构为空"))
    }

    @Test
    fun `空章结构下句号回退到句首占位`() {
        val archive = ResumeArchive()
        archive.remember(mark("b1", 0, 5))
        val verdict = archive.restore("b1", listOf(0, 3)) as ResumeVerdict.Fallback
        assertEquals(0, verdict.mark.sentenceIndex)
        assertTrue(verdict.reason.contains("占位"))
    }
}
