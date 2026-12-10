package io.legado.app.ui.audio

import io.legado.app.ui.audio.AudioProgressBoundary.CHAPTER_INDEX_OUT_OF_RANGE
import io.legado.app.ui.audio.AudioProgressBoundary.CROSS_CHAPTER_BACK
import io.legado.app.ui.audio.AudioProgressBoundary.OFFSET_NEGATIVE
import io.legado.app.ui.audio.AudioProgressBoundary.OFFSET_OVER_CHAPTER
import io.legado.app.ui.audio.AudioProgressBoundary.SPEED_INVALID
import io.legado.app.ui.audio.AudioProgressBoundary.TOTAL_DURATION_INVALID
import io.legado.app.ui.audio.AudioProgressVerdict.Accepted
import io.legado.app.ui.audio.AudioProgressVerdict.Clamped
import io.legado.app.ui.audio.AudioProgressVerdict.Rejected
import io.legado.app.ui.audio.AudioProgressVerdict.SpeedAdjusted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AudioProgressResolver] 断点续播位置恢复判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：章节内偏移 ↔ 全局时间轴互转；越界偏移确定性夹取；倍速变更后
 * 流逝时长重算；切章前进归零、同章保留、回跳拒绝；六类边界各有封闭分支；纯函数同输入两次
 * 一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class AudioProgressResolverTest {

    /** 夹具：三章时长 10s / 20s / 15s，合计 45s。 */
    private val chapters = listOf(10_000L, 20_000L, 15_000L)

    private fun rejected(verdict: AudioProgressVerdict): Rejected = verdict as Rejected

    @Test
    fun `受理主路径全局位置为前序章节累计加章节偏移`() {
        // 红点：全局位置漏算前序累计，或章节 / 偏移串位，globalMs 或 point 断言会红。
        val verdict = AudioProgressResolver.resolveResume(1, chapters, 5_000L, 1f)
        val accepted = verdict as Accepted
        assertEquals(15_000L, accepted.globalMs)
        assertEquals(1, accepted.point.chapterIndex)
        assertEquals(5_000L, accepted.point.chapterOffsetMs)
    }

    @Test
    fun `空时长表拒绝为总时长非法`() {
        // 红点：空表被静默给 0 断点，类型断言或边界码会红。
        val verdict = AudioProgressResolver.resolveResume(0, emptyList(), 0L, 1f)
        assertEquals(TOTAL_DURATION_INVALID, rejected(verdict).code)
    }

    @Test
    fun `总时长为负拒绝为总时长非法`() {
        // 红点：负总时长被兜底成空断点，边界码会红。
        val verdict = AudioProgressResolver.resolveResume(0, listOf(-5_000L), 0L, 1f)
        assertEquals(TOTAL_DURATION_INVALID, rejected(verdict).code)
    }

    @Test
    fun `章节时长为负拒绝为总时长非法`() {
        // 红点：负长章节被当成零长章节受理，边界码会红。
        val verdict = AudioProgressResolver.resolveResume(1, listOf(10_000L, -1L), 0L, 1f)
        assertEquals(TOTAL_DURATION_INVALID, rejected(verdict).code)
    }

    @Test
    fun `偏移为负拒绝为负偏移`() {
        // 红点：负偏移被夹取或放行，类型断言 / 边界码会红。
        val verdict = AudioProgressResolver.resolveResume(0, chapters, -1L, 1f)
        assertEquals(OFFSET_NEGATIVE, rejected(verdict).code)
    }

    @Test
    fun `偏移超章节长拒绝为超章长`() {
        // 红点：超长偏移被上界夹取后受理，类型断言会红。
        val verdict = AudioProgressResolver.resolveResume(0, chapters, 10_001L, 1f)
        assertEquals(OFFSET_OVER_CHAPTER, rejected(verdict).code)
    }

    @Test
    fun `章节序号上越界拒绝为序号越界`() {
        // 红点：越界序号被末章兜底，类型断言 / 边界码会红。
        val verdict = AudioProgressResolver.resolveResume(3, chapters, 0L, 1f)
        assertEquals(CHAPTER_INDEX_OUT_OF_RANGE, rejected(verdict).code)
    }

    @Test
    fun `章节序号下越界拒绝为序号越界`() {
        val verdict = AudioProgressResolver.resolveResume(-1, chapters, 0L, 1f)
        assertEquals(CHAPTER_INDEX_OUT_OF_RANGE, rejected(verdict).code)
    }

    @Test
    fun `倍速为零拒绝为倍速非法`() {
        val verdict = AudioProgressResolver.resolveResume(0, chapters, 0L, 0f)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `倍速为负拒绝为倍速非法`() {
        val verdict = AudioProgressResolver.resolveResume(0, chapters, 0L, -0.5f)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `倍速 NaN 拒绝为倍速非法`() {
        val verdict = AudioProgressResolver.resolveResume(0, chapters, 0L, Float.NaN)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `章节内偏移转全局位置落在第二章起点后`() {
        // 红点：toGlobalMs 漏算首章累计，globalMs 断言会红。
        val verdict = AudioProgressResolver.toGlobalMs(1, chapters, 5_000L)
        val accepted = verdict as Accepted
        assertEquals(15_000L, accepted.globalMs)
        assertEquals(5_000L, accepted.point.chapterOffsetMs)
    }

    @Test
    fun `全局位置定位回首章本地偏移`() {
        // 红点：定位章节错位或本地偏移算错，point 断言会红。
        val verdict = AudioProgressResolver.toLocal(2_000L, chapters)
        val accepted = verdict as Accepted
        assertEquals(0, accepted.point.chapterIndex)
        assertEquals(2_000L, accepted.point.chapterOffsetMs)
    }

    @Test
    fun `全局位置跨章定位到第二章本地偏移`() {
        val verdict = AudioProgressResolver.toLocal(12_000L, chapters)
        val accepted = verdict as Accepted
        assertEquals(1, accepted.point.chapterIndex)
        assertEquals(2_000L, accepted.point.chapterOffsetMs)
    }

    @Test
    fun `全局位置落在末章本地偏移`() {
        val verdict = AudioProgressResolver.toLocal(35_000L, chapters)
        val accepted = verdict as Accepted
        assertEquals(2, accepted.point.chapterIndex)
        assertEquals(5_000L, accepted.point.chapterOffsetMs)
    }

    @Test
    fun `全局位置超总长拒绝为超章长`() {
        val verdict = AudioProgressResolver.toLocal(45_001L, chapters)
        assertEquals(OFFSET_OVER_CHAPTER, rejected(verdict).code)
    }

    @Test
    fun `全局位置为负拒绝为负偏移`() {
        val verdict = AudioProgressResolver.toLocal(-1L, chapters)
        assertEquals(OFFSET_NEGATIVE, rejected(verdict).code)
    }

    @Test
    fun `负偏移夹取下界零并留痕原始值`() {
        // 红点：夹取后丢掉原始值，或夹取值不是 0，字段断言会红。
        val verdict = AudioProgressResolver.clampOffset(-300L, 10_000L)
        val clamped = verdict as Clamped
        assertEquals(-300L, clamped.originalOffsetMs)
        assertEquals(0L, clamped.clampedOffsetMs)
        assertTrue(clamped.notes.first().contains("下界"))
    }

    @Test
    fun `超章长偏移夹取上界为章节长`() {
        val verdict = AudioProgressResolver.clampOffset(12_000L, 10_000L)
        val clamped = verdict as Clamped
        assertEquals(10_000L, clamped.chapterLengthMs)
        assertEquals(10_000L, clamped.clampedOffsetMs)
        assertTrue(clamped.notes.first().contains("上限"))
    }

    @Test
    fun `区间内偏移原值回传不夹取`() {
        val verdict = AudioProgressResolver.clampOffset(4_000L, 10_000L)
        val clamped = verdict as Clamped
        assertEquals(4_000L, clamped.clampedOffsetMs)
        assertTrue(clamped.notes.first().contains("未夹取"))
    }

    @Test
    fun `章节长为负夹取入口拒绝为总时长非法`() {
        val verdict = AudioProgressResolver.clampOffset(0L, -1L)
        assertEquals(TOTAL_DURATION_INVALID, rejected(verdict).code)
    }

    @Test
    fun `倍速翻倍新流逝时长翻倍`() {
        // 红点：媒体位置折算或新速回算算错，mediaOffsetMs / newElapsedMs 断言会红。
        val verdict = AudioProgressResolver.recomputeOnSpeedChange(1_000L, 1f, 2f)
        val adjusted = verdict as SpeedAdjusted
        assertEquals(1_000L, adjusted.mediaOffsetMs)
        assertEquals(2_000L, adjusted.newElapsedMs)
    }

    @Test
    fun `倍速减半新流逝时长减半`() {
        val verdict = AudioProgressResolver.recomputeOnSpeedChange(1_000L, 2f, 1f)
        val adjusted = verdict as SpeedAdjusted
        assertEquals(500L, adjusted.mediaOffsetMs)
        assertEquals(500L, adjusted.newElapsedMs)
    }

    @Test
    fun `原速为零拒绝为倍速非法`() {
        val verdict = AudioProgressResolver.recomputeOnSpeedChange(1_000L, 0f, 1f)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `新速为负拒绝为倍速非法`() {
        val verdict = AudioProgressResolver.recomputeOnSpeedChange(1_000L, 1f, -1f)
        assertEquals(SPEED_INVALID, rejected(verdict).code)
    }

    @Test
    fun `流逝时长为负拒绝为负偏移`() {
        val verdict = AudioProgressResolver.recomputeOnSpeedChange(-1L, 1f, 1f)
        assertEquals(OFFSET_NEGATIVE, rejected(verdict).code)
    }

    @Test
    fun `前进章节偏移确定性归零`() {
        // 红点：前进章保留了旧偏移，resetOffsetMs 断言会红。
        val decision = AudioProgressResolver.switchChapter(0, 1, 3, 4_000L)
        val forward = decision as ChapterSwitchDecision.ForwardChapter
        assertEquals(1, forward.targetIndex)
        assertEquals(0L, forward.resetOffsetMs)
    }

    @Test
    fun `同章节偏移原样保留`() {
        val decision = AudioProgressResolver.switchChapter(1, 1, 3, 4_000L)
        val same = decision as ChapterSwitchDecision.SameChapter
        assertEquals(4_000L, same.keepOffsetMs)
    }

    @Test
    fun `跨章回跳拒绝为回跳边界`() {
        // 红点：回跳被当成前进章放行，类型断言 / 边界码会红。
        val decision = AudioProgressResolver.switchChapter(2, 0, 3, 0L)
        val rejected = decision as ChapterSwitchDecision.Rejected
        assertEquals(CROSS_CHAPTER_BACK, rejected.code)
    }

    @Test
    fun `切换目标序号越界拒绝为序号越界`() {
        val decision = AudioProgressResolver.switchChapter(0, 3, 3, 0L)
        val rejected = decision as ChapterSwitchDecision.Rejected
        assertEquals(CHAPTER_INDEX_OUT_OF_RANGE, rejected.code)
    }

    @Test
    fun `切换保留偏移为负拒绝为负偏移`() {
        val decision = AudioProgressResolver.switchChapter(0, 1, 3, -1L)
        val rejected = decision as ChapterSwitchDecision.Rejected
        assertEquals(OFFSET_NEGATIVE, rejected.code)
    }

    @Test
    fun `纯函数同输入两次判定逐字段一致`() {
        // 红点：内核持有可变累积态或读时钟，两次结果会漂移。
        val first = AudioProgressResolver.resolveResume(1, chapters, 5_000L, 1.5f)
        val second = AudioProgressResolver.resolveResume(1, chapters, 5_000L, 1.5f)
        assertEquals(first, second)
        assertFalse(first === second)
    }

    @Test
    fun `公开倍速常量锚定既有档位区间`() {
        assertEquals(0.5f, AudioProgressResolver.SPEED_FLOOR, 0f)
        assertEquals(3.0f, AudioProgressResolver.SPEED_CEIL, 0f)
        assertEquals(1f, AudioProgressResolver.BASELINE_SPEED, 0f)
        assertTrue(AudioProgressResolver.MAX_CHAPTER_COUNT > 0)
    }
}
