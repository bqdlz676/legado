package io.legado.app.core.a2.rhyme2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rhyme2 三件（Rhyme / Group / RhymeStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：取句末汉字归韵部；多音字取首选标 polyphone；无汉字或
 * 表外字标 noRhyme；同部计数、跨部混押标 mixed 留痕；主韵按票数定；统计逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Rhyme2Test {

    /** 正常：句末汉字归入对应粗韵部。 */
    @Test
    fun finalCharMappedToRhyme() {
        val foot = RhymeExtractor.extract("桃花")
        assertEquals('花', foot.char)
        assertEquals("a", foot.rhyme)
        assertFalse(foot.noRhyme)
    }

    /** 正常：多音字取首选韵部并打 polyphone 标记。 */
    @Test
    fun polyphoneKeepsPreferredRhyme() {
        val foot = RhymeExtractor.extract("石桥斜")
        assertTrue(foot.polyphone)
        assertEquals("e", foot.rhyme)
        assertFalse(foot.noRhyme)
    }

    /** 边界：句末标点不算韵脚，回退取前一个汉字。 */
    @Test
    fun punctuationSkippedForFinalChar() {
        val foot = RhymeExtractor.extract("青山，")
        assertEquals('山', foot.char)
        assertEquals("an", foot.rhyme)
    }

    /** 非法（无汉字）：整句只有拉丁与标点，标 noRhyme。 */
    @Test
    fun nonCjkLineIsNoRhyme() {
        val foot = RhymeExtractor.extract("A。")
        assertTrue(foot.noRhyme)
        assertNull(foot.rhyme)
        assertNull(foot.char)
    }

    /** 非法（表外）：末字查无韵部，标 noRhyme 不猜邻韵。 */
    @Test
    fun unmappedCharIsNoRhyme() {
        val foot = RhymeExtractor.extract("龘")
        assertTrue(foot.noRhyme)
        assertNull(foot.rhyme)
    }

    /** 正常：逐句提取顺序与原句序一致。 */
    @Test
    fun poemOrderPreserved() {
        val foots = RhymeExtractor.extractPoem(listOf("桃花", "青山"))
        assertEquals(listOf('花', '山'), foots.map { it.char })
    }

    /** 正常：同韵部韵脚计数，单部非混押。 */
    @Test
    fun sameRhymeGroupCounted() {
        val foots = RhymeExtractor.extractPoem(listOf("下山", "林间", "归还"))
        val report = RhymeGroup.analyze(foots)
        assertEquals("an", report.mainRhyme)
        assertEquals(3, report.groups["an"])
        assertFalse(report.mixed)
        assertEquals(0, report.noRhymeCount)
    }

    /** 违例：触及两个以上韵部，标 mixed 并保留各部留痕。 */
    @Test
    fun crossRhymeMarkedMixed() {
        val foots = RhymeExtractor.extractPoem(listOf("桃花", "青山", "小溪"))
        val report = RhymeGroup.analyze(foots)
        assertTrue(report.mixed)
        assertEquals(setOf("a", "an", "i"), report.groups.keys)
    }

    /** 正常：主韵取票数最多的韵部，而非首句韵。 */
    @Test
    fun mainRhymeTakesMajority() {
        val foots = RhymeExtractor.extractPoem(listOf("桃花", "家家", "青山"))
        val report = RhymeGroup.analyze(foots)
        assertEquals("a", report.mainRhyme)
        assertEquals(2, report.groups["a"])
    }

    /** 边界：noRhyme 韵脚只计数，不并入韵部分布。 */
    @Test
    fun noRhymeKeptOutOfGroups() {
        val foots = RhymeExtractor.extractPoem(listOf("龘", "桃花"))
        val report = RhymeGroup.analyze(foots)
        assertEquals(1, report.noRhymeCount)
        assertEquals(1, report.rhymeFootCount)
        assertEquals(1, report.groups["a"])
    }

    /** 对账：诗数、noRhyme 篇数、mixed 篇数与主韵分布逐项累加。 */
    @Test
    fun statsCountEachBreakdown() {
        val recorder = RhymeStatsRecorder()
        val clean = RhymeGroup.analyze(RhymeExtractor.extractPoem(listOf("下山", "林间")))
        val mixed = RhymeGroup.analyze(RhymeExtractor.extractPoem(listOf("桃花", "青山")))
        val empty = RhymeGroup.analyze(RhymeExtractor.extractPoem(listOf("龘", "A。")))
        recorder.recordPoem(clean)
        recorder.recordPoem(mixed)
        recorder.recordPoem(empty)
        val stats = recorder.snapshot()
        assertEquals(3L, stats.poemCount)
        assertEquals(1L, stats.noRhymeCount)
        assertEquals(1L, stats.mixedCount)
        assertEquals(1L, stats.distribution["an"])
        assertEquals(1L, stats.distribution["a"])
    }

    /** 兜底：空基线各项归零、分布为空。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = RhymeStatsRecorder().snapshot()
        assertEquals(RhymeStats.Empty, stats)
        assertTrue(stats.distribution.isEmpty())
    }
}
