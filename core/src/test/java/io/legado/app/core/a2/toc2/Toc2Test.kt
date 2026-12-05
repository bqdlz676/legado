package io.legado.app.core.a2.toc2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * toc2 三件（TocHierarchy / Model / TocStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：卷章节类别由序号词判定；类别锚点层级优先，未知类别
 * 退缩进；越级跳变钳回前一层 +1；空序列判非法；树拍平前序回平铺；统计逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Toc2Test {

    /** 正常：一卷两章挂成两层，卷为根，两章为其子节点。 */
    @Test
    fun volumeWithTwoChaptersNestsTwoLevels() {
        val tree = TocHierarchy.buildTree(
            listOf(
                TocHierarchy.parseLine("第一卷 风云", 0),
                TocHierarchy.parseLine("第一章 开端", 0),
                TocHierarchy.parseLine("第二章 展开", 0),
            ),
        )
        assertFalse(tree.invalid)
        assertEquals(1, tree.roots.size)
        assertEquals(2, tree.depth)
        assertEquals(2, tree.roots[0].children.size)
        assertEquals(HeadingKind2.VOLUME, tree.roots[0].kind)
    }

    /** 正常：「回」与「章」同归章类。 */
    @Test
    fun huiIsClassifiedAsChapter() {
        val line = TocHierarchy.parseLine("第一回 缘起", 0)
        assertEquals(HeadingKind2.CHAPTER, line.kind)
        assertEquals(1, line.level)
    }

    /** 正常：节挂在章下，形成三层深度。 */
    @Test
    fun sectionsNestUnderChapter() {
        val tree = TocHierarchy.buildTree(
            listOf(
                TocHierarchy.parseLine("第一章 正文", 0),
                TocHierarchy.parseLine("第一节 小节一", 0),
                TocHierarchy.parseLine("第二节 小节二", 0),
            ),
        )
        assertEquals(1, tree.roots.size)
        assertEquals(3, tree.depth)
        assertEquals(2, tree.roots[0].children.size)
        assertEquals(HeadingKind2.SECTION, tree.roots[0].children[0].kind)
    }

    /** 正常：序号从标题剥离，类别字不残留在标题正文里。 */
    @Test
    fun splitNumberStripsOrdinalAndKindWord() {
        val line = TocHierarchy.parseLine("第一章 开端", 0)
        assertEquals("一", line.number)
        assertEquals("开端", line.title)
    }

    /** 边界：类别锚点层级 卷=0、章=1、节=2。 */
    @Test
    fun anchorLevelsAreVolumeZeroChapterOneSectionTwo() {
        assertEquals(0, TocHierarchy.inferLevel(HeadingKind2.VOLUME, 0))
        assertEquals(1, TocHierarchy.inferLevel(HeadingKind2.CHAPTER, 0))
        assertEquals(2, TocHierarchy.inferLevel(HeadingKind2.SECTION, 0))
    }

    /** 正常：树拍平回平铺序列，前序次序与标题一一对应。 */
    @Test
    fun flattenRestoresPreorderTitles() {
        val tree = TocHierarchy.buildTree(
            listOf(
                TocHierarchy.parseLine("第一卷 风云", 0),
                TocHierarchy.parseLine("第一章 开端", 0),
                TocHierarchy.parseLine("第一节 小节一", 0),
            ),
        )
        val flat = TocHierarchy.flatten(tree)
        assertEquals(3, flat.size)
        assertEquals("风云", flat[0].title)
        assertEquals("开端", flat[1].title)
        assertEquals("小节一", flat[2].title)
    }

    /** 正常：无序号词的平铺行全部挂顶层，深度为 1。 */
    @Test
    fun plainLinesStayTopLevel() {
        val tree = TocHierarchy.buildTree(
            listOf(
                TocHierarchy.parseLine("楔子", 0),
                TocHierarchy.parseLine("尾声", 0),
            ),
        )
        assertEquals(2, tree.roots.size)
        assertEquals(1, tree.depth)
    }

    /** 边界：无序号词且无序号文本的标题标推定态。 */
    @Test
    fun unknownWithoutNumberIsAssumed() {
        val line = TocHierarchy.parseLine("无题一节文字", 0)
        assertEquals(Mark2.ASSUMED, line.mark)
        assertNull(line.number)
    }

    /** 边界：层级越级（0 直接到 2）钳回 1，记一次跳变修补。 */
    @Test
    fun levelJumpOverOneIsClampedToPreviousPlusOne() {
        val tree = TocHierarchy.buildTree(
            listOf(
                TocHierarchy.parseLine("第一卷 风云", 0),
                TocLine2("深节", 2, null, "深节", HeadingKind2.UNKNOWN, 2, Mark2.PLAIN),
            ),
        )
        assertEquals(1, tree.repairedJumps)
        assertEquals(1, tree.clampedCount)
        assertEquals(1, tree.roots[0].children[0].level)
    }

    /** 边界：负缩进钳到 0，不出现负层级节点。 */
    @Test
    fun negativeIndentClampsToZero() {
        val (level, mark) = TocHierarchy.repairJump(-1, -3)
        assertEquals(0, level)
        assertEquals(Mark2.CLAMPED, mark)
    }

    /** 非法：空序列建树回执为空树且 invalid 为 true。 */
    @Test
    fun emptyTreeIsInvalidWithZeroDepth() {
        val tree = TocHierarchy.buildTree(emptyList())
        assertTrue(tree.invalid)
        assertTrue(tree.roots.isEmpty())
        assertEquals(0, tree.depth)
    }

    /** 边界：未知类别按缩进推定层级，缩进 1 即层级 1。 */
    @Test
    fun unknownKindFallsBackToIndentLevel() {
        assertEquals(1, TocHierarchy.inferLevel(HeadingKind2.UNKNOWN, 1))
        assertEquals(2, TocHierarchy.inferLevel(HeadingKind2.FLAT, 2))
    }

    /** 正常：同层兄弟并列，第二条章不挂到第一条章之下。 */
    @Test
    fun sameLevelSiblingsStaySideBySide() {
        val tree = TocHierarchy.buildTree(
            listOf(
                TocHierarchy.parseLine("第一卷 风云", 0),
                TocHierarchy.parseLine("第一章 甲", 0),
                TocHierarchy.parseLine("第二章 乙", 0),
            ),
        )
        val volume = tree.roots[0]
        assertEquals(2, volume.children.size)
        assertEquals("甲", volume.children[0].title)
        assertEquals("乙", volume.children[1].title)
    }

    /** 正常：累加器跨两轮累计，条目数与轮次逐项对账。 */
    @Test
    fun recorderAccumulatesAcrossTrees() {
        val recorder = TocStats2Recorder()
        recorder.record(
            TocHierarchy.buildTree(listOf(TocHierarchy.parseLine("第一章 甲", 0))),
        )
        recorder.record(
            TocHierarchy.buildTree(
                listOf(
                    TocHierarchy.parseLine("第一卷 卷", 0),
                    TocHierarchy.parseLine("第二章 乙", 0),
                ),
            ),
        )
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(3, stats.lineCount)
        assertEquals(2, stats.chapterCount)
        assertEquals(1, stats.volumeCount)
    }

    /** 非法：空白行标 INVALID，整批全空时回执 invalid。 */
    @Test
    fun blankLineIsInvalidAndCounted() {
        val tree = TocHierarchy.buildTree(listOf(TocHierarchy.parseLine("   ", 0)))
        assertEquals(1, tree.invalidCount)
        assertTrue(tree.invalid)
        assertEquals(Mark2.INVALID, TocHierarchy.parseLine("", 0).mark)
    }
}
