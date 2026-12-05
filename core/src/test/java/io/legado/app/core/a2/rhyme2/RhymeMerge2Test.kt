package io.legado.app.core.a2.rhyme2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rhyme2 韵脚归并内核（RhymeMerge2 / Merger2 / RhymeMergeStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：末字归部；主韵按票数、并列先到先得；出韵只标注不归一；
 * 表外字标 unknown；闭包沿邻韵通押传递扩部；空白种子返空闭包并钳制。
 */
class RhymeMerge2Test {

    /** 正例：定位句末汉字并归平水韵部。 */
    @Test
    fun locateLastHanziBasic() {
        val foot = RhymeMerge2.locate("床前明月光", 0)
        assertEquals('光', foot.char)
        assertEquals(4, foot.lineOffset)
        assertEquals("yang", foot.rhyme)
        assertFalse(foot.unknown)
    }

    /** 边界：句尾标点不影响定位；表外字标 unknown。 */
    @Test
    fun locateTrailingPunctUnknown() {
        val foot = RhymeMerge2.locate("春眠不觉晓，", 1)
        assertEquals('晓', foot.char)
        assertEquals(4, foot.lineOffset)
        assertTrue(foot.unknown)
        assertNull(foot.rhyme)
    }

    /** 正例：同部押韵归并，主韵唯一，无出韵。 */
    @Test
    fun mergeSameRhymePlain() {
        val report = RhymeMerge2.merge(listOf("闲寻春涧花", "归卧故山家", "静看晚天霞"))
        assertEquals("ma", report.mainRhyme)
        assertEquals(1, report.groups.size)
        assertEquals(0, report.offRhymeCount)
        assertFalse(report.mixed)
        assertEquals(RhymeMark2.PLAIN, report.mark)
    }

    /** 边界：混入别部韵脚标 1 处出韵，全篇走推定态。 */
    @Test
    fun offRhymeFlaggedOnDifferentDept() {
        val report = RhymeMerge2.merge(listOf("闲寻春涧花", "归卧故山家", "静看晚天霞", "长风卷地起北风"))
        assertEquals("ma", report.mainRhyme)
        assertEquals(1, report.offRhymeCount)
        assertEquals(RhymeMark2.ASSUMED, report.mark)
    }

    /** 正例：触及两个韵部即判混押。 */
    @Test
    fun mixedRhymeDetected() {
        val report = RhymeMerge2.merge(listOf("涧底落花", "山间松风"))
        assertTrue(report.mixed)
        assertEquals(2, report.groups.size)
    }

    /** 边界：查无韵部的韵脚计入 noRhyme。 */
    @Test
    fun noRhymeCountForUnknown() {
        val report = RhymeMerge2.merge(listOf("涧底落花", "不知所云"))
        assertEquals(1, report.noRhymeCount)
    }

    /** 非法：空篇判 INVALID，无主韵部。 */
    @Test
    fun emptyInputInvalid() {
        val report = RhymeMerge2.merge(emptyList())
        assertEquals(RhymeMark2.INVALID, report.mark)
        assertNull(report.mainRhyme)
        assertTrue(report.foots.isEmpty())
    }

    /** 正例：闭包展开收回本部全部收录字。 */
    @Test
    fun closureExpandsSeedGroup() {
        val closure = RhymeMerge2.expand("ma")
        assertTrue(closure.members.contains('花'))
        assertTrue(closure.members.contains('家'))
        assertTrue(closure.members.contains('霞'))
        assertEquals(closure.members.size, closure.expanded.size)
        assertEquals(RhymeMark2.PLAIN, closure.mark)
    }

    /** 正例：邻韵通押沿关系传递，相连韵部一并进闭包。 */
    @Test
    fun closureNeighborTransitive() {
        val closure = RhymeMerge2.expand("han")
        assertTrue(closure.connected.contains("shan"))
        assertTrue(closure.connected.contains("xian"))
        assertTrue(closure.expanded.contains('山'))
        assertTrue(closure.expanded.contains('天'))
    }

    /** 非法兜底：空白种子返空闭包并标 CLAMPED。 */
    @Test
    fun closureBlankSeedClamped() {
        val closure = RhymeMerge2.expand("")
        assertEquals(RhymeMark2.CLAMPED, closure.mark)
        assertTrue(closure.members.isEmpty())
        assertTrue(closure.expanded.isEmpty())
    }

    /** 非法兜底：句中无汉字，韵脚为空、下标 -1。 */
    @Test
    fun locateNoHanziLine() {
        val foot = RhymeMerge2.locate("!!!", 2)
        assertNull(foot.char)
        assertEquals(-1, foot.lineOffset)
        assertTrue(foot.unknown)
    }

    /** 正例：分组键按首次出现次序保留。 */
    @Test
    fun groupsPreserveFirstAppearanceOrder() {
        val report = RhymeMerge2.merge(listOf("涧底落花", "山间松风"))
        assertEquals(listOf("ma", "dong"), report.groups.keys.toList())
    }

    /** 统计：正常归并入账，韵脚 / 主韵 / 三态分桶对账。 */
    @Test
    fun statsRecorderMergePlain() {
        val report = RhymeMerge2.merge(listOf("闲寻春涧花", "归卧故山家", "静看晚天霞"))
        val recorder = RhymeMergeStats2Recorder()
        recorder.recordMerge(report)
        val snap = recorder.snapshot()
        assertEquals(1, snap.rounds)
        assertEquals(3, snap.footCount)
        assertEquals(1, snap.mainRhymeCount)
        assertEquals(0, snap.offRhymeCount)
        assertEquals(0, snap.assumedCount)
    }

    /** 边界：两组票数并列，主韵取先出现的一组。 */
    @Test
    fun mainRhymeTieGoesToFirstAppearance() {
        val report = RhymeMerge2.merge(listOf("涧底落花", "山间松风"))
        assertEquals("ma", report.mainRhyme)
    }

    /** 统计：非法归并与钳制闭包入账，展开字数为 0。 */
    @Test
    fun statsRecorderClosureAndInvalid() {
        val recorder = RhymeMergeStats2Recorder()
        recorder.recordMerge(RhymeMerge2.merge(emptyList()))
        recorder.recordClosure(RhymeMerge2.expand(""))
        val snap = recorder.snapshot()
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(0, snap.closureExpandedCount)
        assertEquals(RhymeMergeStats2.Empty, RhymeMergeStats2.Empty)
    }
}
