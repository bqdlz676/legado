package io.legado.app.core.a2.listmk2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * listmk2 三件（ListKernel2 / ListMark2 / List2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：有序 / 无序识别；多级缩进层级；起始序号；
 * 空行记松散不终止；非条目行 / 回缩进终止；层级跳变收回；残差与混用推定。
 */
class Listmk2Test {

    /** 正例：两个 `-` 无序条目，紧密列表，无起始序号，PLAIN。 */
    @Test
    fun plainUnorderedDash() {
        val block = ListKernel2.parseBlock(listOf("- 甲", "- 乙"), 0)!!
        assertEquals(2, block.items.size)
        assertEquals(MarkerKind2.UNORDERED, block.items[0].marker.kind)
        assertEquals(MarkerKind2.UNORDERED, block.items[1].marker.kind)
        assertEquals(Tightness2.TIGHT, block.tightness)
        assertNull(block.startNumber)
        assertEquals(0, block.maxLevel)
        assertFalse(block.mixedBullets)
        assertEquals(List2Mark2.PLAIN, block.mark)
    }

    /** 正例：有序 `.` 编号，起始序号 1，序号 1 / 2 逐条目落位。 */
    @Test
    fun orderedStartNumber() {
        val block = ListKernel2.parseBlock(listOf("1. 甲", "2. 乙"), 0)!!
        assertEquals(MarkerKind2.ORDERED, block.items[0].marker.kind)
        assertEquals(1, block.startNumber)
        assertEquals(1, block.items[0].marker.number)
        assertEquals(2, block.items[1].marker.number)
        assertEquals('.', block.items[0].marker.bullet)
    }

    /** 正例：`)` 分隔有序编号识别为有序族。 */
    @Test
    fun orderedParenDelimiter() {
        val block = ListKernel2.parseBlock(listOf("1) 甲"), 0)!!
        assertEquals(MarkerKind2.ORDERED, block.items[0].marker.kind)
        assertEquals(')', block.items[0].marker.bullet)
        assertEquals(1, block.items[0].marker.number)
    }

    /** 正例：非 1 起始有序列表，起始序号 5 原样保留。 */
    @Test
    fun orderedStartFive() {
        val block = ListKernel2.parseBlock(listOf("5. 甲", "6. 乙"), 0)!!
        assertEquals(5, block.startNumber)
        assertEquals(6, block.items[1].marker.number)
    }

    /** 正例：两级嵌套，子级缩进 2 空格落层级 1，最大层级 1。 */
    @Test
    fun nestedLevel() {
        val block = ListKernel2.parseBlock(listOf("- 根", "  - 子"), 0)!!
        assertEquals(2, block.items.size)
        assertEquals(0, block.items[0].marker.level)
        assertEquals(1, block.items[1].marker.level)
        assertEquals(1, block.maxLevel)
    }

    /** 边界：条目间空行记松散，不终止块；块占去 3 行。 */
    @Test
    fun looseBlankBetween() {
        val block = ListKernel2.parseBlock(listOf("- 甲", "", "- 乙"), 0)!!
        assertEquals(Tightness2.LOOSE, block.tightness)
        assertEquals(2, block.items.size)
        assertEquals(3, block.consumedLines)
    }

    /** 推定：`-` 与 `*` 符号混用，mixedBullets 落位，标 ASSUMED。 */
    @Test
    fun mixedBulletsAssumed() {
        val block = ListKernel2.parseBlock(listOf("- 甲", "* 乙"), 0)!!
        assertTrue(block.mixedBullets)
        assertEquals(List2Mark2.ASSUMED, block.mark)
    }

    /** 推定：子级缩进 3 空格不能被单位 2 整除，残差记 ASSUMED。 */
    @Test
    fun indentResidualAssumed() {
        val block = ListKernel2.parseBlock(listOf("- 甲", "   - 乙"), 0)!!
        assertEquals(1, block.items[1].marker.level)
        assertEquals(List2Mark2.ASSUMED, block.mark)
    }

    /** 钳制：一层直跳四层（8 空格），收回为上一层 +1，标 CLAMPED。 */
    @Test
    fun overJumpClamped() {
        val block = ListKernel2.parseBlock(listOf("- 甲", "        - 深"), 0)!!
        assertEquals(1, block.items[1].marker.level)
        assertEquals(List2Mark2.CLAMPED, block.mark)
        assertTrue(block.issues.contains("level-clamp@1"))
    }

    /** 正例：`*` 同符号两条目识别为无序，不记混用。 */
    @Test
    fun starBulletPlain() {
        val block = ListKernel2.parseBlock(listOf("* 甲", "* 乙"), 0)!!
        assertEquals(MarkerKind2.UNORDERED, block.items[0].marker.kind)
        assertFalse(block.mixedBullets)
        assertEquals(List2Mark2.PLAIN, block.mark)
    }

    /** 边界：非条目段落触发边界收口，块外段落计非条目行。 */
    @Test
    fun boundaryStopsAtPlain() {
        val scan = ListKernel2.scan(listOf("- 甲", "普通段落"))
        assertEquals(1, scan.blocks.size)
        assertEquals(1, scan.blocks[0].items.size)
        assertEquals(1, scan.nonItemLines)
    }

    /** 非法：有序序号 0 非正，判 INVALID 并留痕。 */
    @Test
    fun orderedZeroInvalid() {
        val block = ListKernel2.parseBlock(listOf("0. 甲"), 0)!!
        assertEquals(List2Mark2.INVALID, block.mark)
        assertTrue(block.issues.contains("non-positive-number"))
    }

    /** 边界：子级之后回缩进的普通行终止列表块。 */
    @Test
    fun dedentEndsBlock() {
        val scan = ListKernel2.scan(listOf("- 甲", "  - 子", "普通段落"))
        assertEquals(1, scan.blocks.size)
        assertEquals(2, scan.blocks[0].items.size)
        assertEquals(1, scan.nonItemLines)
    }

    /** 正例：段落隔开两个列表块分别入账。 */
    @Test
    fun scanTwoBlocks() {
        val scan = ListKernel2.scan(listOf("- 甲", "", "- 乙", "段落", "* 丙"))
        assertEquals(2, scan.blocks.size)
        assertEquals(2, scan.blocks[0].items.size)
        assertEquals(1, scan.blocks[1].items.size)
        assertEquals(1, scan.nonItemLines)
    }

    /** 计数：累加器对账轮次 / 块数 / 条目数 / 混用与推定分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val plain = ListKernel2.parseBlock(listOf("- 甲", "- 乙"), 0)!!
        val mixed = ListKernel2.parseBlock(listOf("- 丙", "* 丁"), 0)!!
        val recorder = List2Stats2Recorder()
        recorder.record(plain)
        recorder.record(mixed)
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(2, snap.blockCount)
        assertEquals(4, snap.itemCount)
        assertEquals(0, snap.orderedCount)
        assertEquals(4, snap.unorderedCount)
        assertEquals(0, snap.looseCount)
        assertEquals(0, snap.nestedCount)
        assertEquals(1, snap.mixedBulletCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, List2Stats2.Empty.rounds)
        assertEquals(0, List2Stats2.Empty.invalidCount)
    }
}
