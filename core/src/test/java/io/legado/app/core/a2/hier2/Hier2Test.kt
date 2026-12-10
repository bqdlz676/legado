package io.legado.app.core.a2.hier2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hier2 三件（Hierarchy2 / NumberKind2 / HierStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：点分 / 顿号 / 括号 / 带圈 / 罗马混排映射同一层级轴；
 * 跳级压回上一层级 +1 并留痕；重复编号标注 ASSUMED；无体例行判 INVALID；
 * 统计分项对账。
 */
class Hier2Test {

    /** 正常：点分两级编号 1.1，层级 2，序列展开 [1,1]。 */
    @Test
    fun arabicDotTwoLevel() {
        val node = Hierarchy2.parseLine("1.1 概述")
        assertEquals(HierKind2.ARABIC_DOT, node.kind)
        assertEquals(2, node.level)
        assertEquals(listOf(1, 1), node.sequence)
        assertEquals("概述", node.label)
        assertEquals(Mark2.PLAIN, node.mark)
    }

    /** 正常：点分三级编号 2.3.4，层级 3。 */
    @Test
    fun arabicDotThreeLevel() {
        val node = Hierarchy2.parseLine("2.3.4 细节")
        assertEquals(3, node.level)
        assertEquals(listOf(2, 3, 4), node.sequence)
    }

    /** 正常：中文顿号「一、」归第 1 层。 */
    @Test
    fun chineseDun() {
        val node = Hierarchy2.parseLine("一、 总则")
        assertEquals(HierKind2.CHINESE_DUN, node.kind)
        assertEquals(1, node.level)
        assertEquals(listOf(1), node.sequence)
    }

    /** 正常：全角括号「（二）」归第 2 层。 */
    @Test
    fun parenChineseFullWidth() {
        val node = Hierarchy2.parseLine("（二）款项")
        assertEquals(HierKind2.PAREN_CHINESE, node.kind)
        assertEquals(2, node.level)
        assertEquals(listOf(2), node.sequence)
    }

    /** 正常：半角括号「(三)」同样归第 2 层。 */
    @Test
    fun parenChineseHalfWidth() {
        val node = Hierarchy2.parseLine("(三) 款项")
        assertEquals(HierKind2.PAREN_CHINESE, node.kind)
        assertEquals(listOf(3), node.sequence)
    }

    /** 正常：带圈数字「③」归第 3 层。 */
    @Test
    fun circled() {
        val node = Hierarchy2.parseLine("③ 备注")
        assertEquals(HierKind2.CIRCLED, node.kind)
        assertEquals(3, node.level)
        assertEquals(listOf(3), node.sequence)
    }

    /** 正常：罗马数字「IV.」归第 2 层，序列值 4。 */
    @Test
    fun roman() {
        val node = Hierarchy2.parseLine("IV. 小节")
        assertEquals(HierKind2.ROMAN, node.kind)
        assertEquals(2, node.level)
        assertEquals(listOf(4), node.sequence)
    }

    /** 正常：混排三种体例落在同一层级轴，层级依次 1 / 2 / 2。 */
    @Test
    fun mixedMappingAxis() {
        val nodes = Hierarchy2.normalize(listOf("一、 总", "1.1 分", "（一） 子"))
        assertEquals(HierKind2.CHINESE_DUN, nodes[0].kind)
        assertEquals(HierKind2.ARABIC_DOT, nodes[1].kind)
        assertEquals(HierKind2.PAREN_CHINESE, nodes[2].kind)
        assertEquals(listOf(1, 2, 2), nodes.map { it.level })
    }

    /** 边界：层级跳级（1 层直跳 3 层）压回 2 层，记 CLAMPED 并 repaired 留痕。 */
    @Test
    fun jumpLevelRepaired() {
        val nodes = Hierarchy2.normalize(listOf("一、 总", "3.3.3 跳级"))
        val jumped = nodes[1]
        assertEquals(2, jumped.level)
        assertTrue(jumped.repaired)
        assertEquals(Mark2.CLAMPED, jumped.mark)
    }

    /** 正常：同体例同序列再次出现，标 duplicate 与 ASSUMED，条目不删。 */
    @Test
    fun duplicateMarked() {
        val nodes = Hierarchy2.normalize(listOf("一、 甲", "一、 乙"))
        assertFalse(nodes[0].duplicate)
        assertTrue(nodes[1].duplicate)
        assertEquals(Mark2.ASSUMED, nodes[1].mark)
    }

    /** 非法：行首无任何编号体例，记 NONE / INVALID，层级 0、序列空。 */
    @Test
    fun nonMarkerLineInvalid() {
        val node = Hierarchy2.parseLine("没有编号的正文")
        assertEquals(HierKind2.NONE, node.kind)
        assertEquals(0, node.level)
        assertTrue(node.sequence.isEmpty())
        assertEquals(Mark2.INVALID, node.mark)
    }

    /** 边界：中文数字「十一」解析为 11。 */
    @Test
    fun chineseNumeralEleven() {
        val node = Hierarchy2.parseLine("十一、 章节")
        assertEquals(listOf(11), node.sequence)
    }

    /** 边界：带圈数字 ⑳ 解析为 20。 */
    @Test
    fun circledTwenty() {
        val node = Hierarchy2.parseLine("⑳ 尾注")
        assertEquals(listOf(20), node.sequence)
    }

    /** 非法：罗马数字后无点 / 顿号分隔，体例不成立，回落 NONE / INVALID。 */
    @Test
    fun romanWithoutTrailingMarkInvalid() {
        val node = Hierarchy2.parseLine("IV 小节")
        assertEquals(HierKind2.NONE, node.kind)
        assertEquals(Mark2.INVALID, node.mark)
    }

    /** 边界：累加器对账体例分项、修补 / 重复 / 三态分桶与最深层级。 */
    @Test
    fun snapshotBucketsAndRecorder() {
        val nodes = Hierarchy2.normalize(
            listOf("一、 总", "1.1 分", "（一） 子", "③ 注", "IV. 节", "一、 重", "无编号行")
        )
        val recorder = HierStats2Recorder()
        recorder.recordNodes(nodes)
        val stats = recorder.snapshot()
        assertEquals(7, stats.nodeCount)
        assertEquals(1, stats.arabicCount)
        assertEquals(2, stats.dunCount)
        assertEquals(1, stats.parenCount)
        assertEquals(1, stats.circledCount)
        assertEquals(1, stats.romanCount)
        assertEquals(1, stats.duplicateCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(3, stats.maxLevel)
        assertEquals(HierStats2.Empty, HierStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
