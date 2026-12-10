package io.legado.app.core.a2.refresh2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * refresh2 三件（Trigger / Merge / RefreshStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：定时 / 手动 / 回前台三型识别；同章短时重复标
 * debounced 丢弃；未知型与空章键判 invalid 忽略；新章追加、旧章变化标 updated
 * 留旧版快照、远端缺章标 shrunk 不删本地；统计计数逐项对账。
 */
class Refresh2Test {

    /** 正常：手动触发识别成功并接收。 */
    @Test
    fun manualTriggerAccepted() {
        val debouncer = TriggerDebouncer(1_000)
        val outcome = debouncer.submit("manual", "chapter-1", timestampMs = 0)
        assertTrue(outcome.accepted)
        assertFalse(outcome.debounced)
        assertFalse(outcome.invalid)
        assertEquals(TriggerType.MANUAL, outcome.type)
    }

    /** 正常：定时与回前台两型同样识别成功。 */
    @Test
    fun periodicAndForegroundRecognized() {
        val debouncer = TriggerDebouncer(1_000)
        val periodic = debouncer.submit("periodic", "chapter-2", timestampMs = 0)
        val foreground = debouncer.submit("foreground", "chapter-3", timestampMs = 0)
        assertEquals(TriggerType.PERIODIC, periodic.type)
        assertEquals(TriggerType.FOREGROUND, foreground.type)
        assertTrue(periodic.accepted)
        assertTrue(foreground.accepted)
    }

    /** 边界：同章窗口内重复触发标 debounced 丢弃；出窗口后再次接收。 */
    @Test
    fun sameChapterWithinWindowIsDebounced() {
        val debouncer = TriggerDebouncer(1_000)
        val first = debouncer.submit("manual", "chapter-4", timestampMs = 0)
        val second = debouncer.submit("manual", "chapter-4", timestampMs = 500)
        val third = debouncer.submit("manual", "chapter-4", timestampMs = 1_000)
        assertTrue(first.accepted)
        assertTrue(second.debounced)
        assertFalse(second.accepted)
        assertTrue(third.accepted)
    }

    /** 正常：不同章互不防抖，两次都放行。 */
    @Test
    fun differentChaptersNotDebounced() {
        val debouncer = TriggerDebouncer(1_000)
        val a = debouncer.submit("periodic", "chapter-a", timestampMs = 0)
        val b = debouncer.submit("periodic", "chapter-b", timestampMs = 100)
        assertTrue(a.accepted)
        assertTrue(b.accepted)
        assertFalse(b.debounced)
    }

    /** 非法输入：未知触发型判 invalid，忽略不留状态。 */
    @Test
    fun unknownTypeIsInvalid() {
        val debouncer = TriggerDebouncer(1_000)
        val outcome = debouncer.submit("voice", "chapter-5", timestampMs = 0)
        assertTrue(outcome.invalid)
        assertNull(outcome.type)
        assertFalse(outcome.accepted)
    }

    /** 非法输入：章键空白判 invalid。 */
    @Test
    fun blankChapterKeyIsInvalid() {
        val debouncer = TriggerDebouncer(1_000)
        assertTrue(debouncer.submit("manual", "  ", timestampMs = 0).invalid)
        assertTrue(debouncer.submit("manual", "", timestampMs = 0).invalid)
    }

    /** 非法输入：防抖窗口 ≤0 配置非法，全部触发按 invalid 忽略。 */
    @Test
    fun nonPositiveWindowIsInvalidConfig() {
        val debouncer = TriggerDebouncer(0)
        assertTrue(debouncer.submit("manual", "chapter-6", timestampMs = 0).invalid)
        val negative = TriggerDebouncer(-1)
        assertTrue(negative.submit("periodic", "chapter-7", timestampMs = 0).invalid)
    }

    /** 正常：远端多出的章标 NEW 追加进序列。 */
    @Test
    fun mergeAppendsNewChapter() {
        val result = Merge.merge(
            local = listOf(LocalChapter(0, "第一章", "旧文")),
            remote = listOf(
                LocalChapter(0, "第一章", "旧文"),
                LocalChapter(1, "第二章", "新文"),
            ),
        )
        assertEquals(2, result.chapters.size)
        assertEquals(ChapterStatus.NEW, result.chapters[1].status)
        assertNull(result.chapters[1].oldSnapshot)
        assertFalse(result.shrunk)
    }

    /** 正常：旧章正文变化标 UPDATED，旧版快照保留在 oldSnapshot。 */
    @Test
    fun mergeUpdatedKeepsOldSnapshot() {
        val result = Merge.merge(
            local = listOf(LocalChapter(0, "第一章", "初稿正文")),
            remote = listOf(LocalChapter(0, "第一章", "修订正文")),
        )
        val merged = result.chapters.first()
        assertEquals(ChapterStatus.UPDATED, merged.status)
        assertEquals("修订正文", merged.content)
        assertEquals("初稿正文", merged.oldSnapshot)
        assertEquals(1L, result.updatedCount)
    }

    /** 正常：正文未变标 UNCHANGED，不留快照。 */
    @Test
    fun mergeUnchangedKeepsNoSnapshot() {
        val result = Merge.merge(
            local = listOf(LocalChapter(0, "第一章", "稳定正文")),
            remote = listOf(LocalChapter(0, "第一章", "稳定正文")),
        )
        assertEquals(ChapterStatus.UNCHANGED, result.chapters[0].status)
        assertNull(result.chapters[0].oldSnapshot)
        assertEquals(0L, result.updatedCount)
    }

    /** 边界：本地有、远端缺的章标 REMOTE_MISSING 保留本地稿，不删除。 */
    @Test
    fun mergeRemoteMissingKeepsLocal() {
        val result = Merge.merge(
            local = listOf(
                LocalChapter(0, "第一章", "本地一"),
                LocalChapter(1, "第二章", "本地二"),
            ),
            remote = listOf(LocalChapter(0, "第一章", "本地一")),
        )
        val missing = result.chapters.first { it.status == ChapterStatus.REMOTE_MISSING }
        assertEquals(1, missing.index)
        assertEquals("本地二", missing.content)
        assertTrue(result.shrunk)
    }

    /** 边界：远端章数少于本地即判 shrunk，本地稿仍全量保留。 */
    @Test
    fun mergeShorterRemoteMarksShrunk() {
        val result = Merge.merge(
            local = listOf(
                LocalChapter(0, "一", "a"),
                LocalChapter(1, "二", "b"),
                LocalChapter(2, "三", "c"),
            ),
            remote = listOf(LocalChapter(0, "一", "a")),
        )
        assertTrue(result.shrunk)
        assertEquals(3, result.chapters.size)
    }

    /** 对账：触发三型各计，防抖与非法分别留痕；合并计更新章数与缺章次数。 */
    @Test
    fun statsRecordTriggerTypesAndMerge() {
        val debouncer = TriggerDebouncer(1_000)
        val outcomes = listOf(
            debouncer.submit("periodic", "s-1", 0),
            debouncer.submit("manual", "s-2", 0),
            debouncer.submit("foreground", "s-3", 0),
            debouncer.submit("manual", "s-2", 300),
            debouncer.submit("voice", "s-4", 0),
        )
        val merged = Merge.merge(
            local = listOf(
                LocalChapter(0, "一", "旧"),
                LocalChapter(1, "二", "本地"),
            ),
            remote = listOf(LocalChapter(0, "一", "新")),
        )

        val recorder = RefreshStatsRecorder()
        outcomes.forEach { recorder.recordTrigger(it) }
        recorder.recordMerge(merged)
        val stats = recorder.snapshot()

        assertEquals(5L, stats.triggerCount)
        assertEquals(1L, stats.periodicCount)
        // 两次手动提交（一次接收、一次防抖丢弃）都计入手动型次数，防抖另单列。
        assertEquals(2L, stats.manualCount)
        assertEquals(1L, stats.foregroundCount)
        assertEquals(1L, stats.debouncedCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.updatedCount)
        assertEquals(1L, stats.shrunkCount)
    }

    /** 对账：空基线八项归零，不除零不误计。 */
    @Test
    fun statsEmptyBaseline() {
        assertEquals(0L, RefreshStats.Empty.triggerCount)
        assertEquals(0L, RefreshStats.Empty.invalidCount)
        val fresh = RefreshStatsRecorder().snapshot()
        assertEquals(0L, fresh.triggerCount)
        assertEquals(0L, fresh.updatedCount)
        assertEquals(0L, fresh.shrunkCount)
    }
}
