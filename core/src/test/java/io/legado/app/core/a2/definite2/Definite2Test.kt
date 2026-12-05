package io.legado.app.core.a2.definite2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * definite2 三件（DefKernel2 / DefPair2 / Definite2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：术语 / 释义配对；多行续行空格合并；空释义标注；
 * 续行缩进层级推断；回缩进 / 空行 / 块外文本边界收口；跳变收回与残差推定。
 */
class Definite2Test {

    /** 正例：ASCII 冒号内联配对，术语 / 释义落位，内联形态，PLAIN。 */
    @Test
    fun inlineColonAscii() {
        val block = DefKernel2.parseBlock(listOf("天牛: 昆虫"), 0)!!
        assertEquals(1, block.entries.size)
        val entry = block.entries[0]
        assertEquals("天牛", entry.term)
        assertEquals("昆虫", entry.joined)
        assertTrue(entry.inline)
        assertFalse(entry.emptyDef)
        assertEquals(0, entry.level)
        assertEquals(Definite2Mark2.PLAIN, entry.mark)
    }

    /** 正例：全角冒号 `：` 内联配对同样切分。 */
    @Test
    fun inlineFullwidthColon() {
        val block = DefKernel2.parseBlock(listOf("天牛：昆虫"), 0)!!
        assertEquals("天牛", block.entries[0].term)
        assertEquals("昆虫", block.entries[0].joined)
    }

    /** 正例：两行形态，术语行后缩进续行并入释义，层级 1。 */
    @Test
    fun twoLineContinuation() {
        val block = DefKernel2.parseBlock(listOf("天牛", "  鞘翅目昆虫"), 0)!!
        val entry = block.entries[0]
        assertEquals("天牛", entry.term)
        assertEquals("鞘翅目昆虫", entry.joined)
        assertFalse(entry.inline)
        assertEquals(1, entry.level)
        assertEquals(Definite2Mark2.PLAIN, entry.mark)
    }

    /** 正例：两条续行按顺序入账，合并文本以空格连接。 */
    @Test
    fun multiLineContinuationJoined() {
        val block = DefKernel2.parseBlock(listOf("天牛", "  鞘翅目", "  多食性"), 0)!!
        val entry = block.entries[0]
        assertEquals(2, entry.definition.size)
        assertEquals("鞘翅目 多食性", entry.joined)
    }

    /** 边界：内联冒号后空白，空释义标注成立，标 ASSUMED 并留痕。 */
    @Test
    fun emptyInlineDefAssumed() {
        val block = DefKernel2.parseBlock(listOf("天牛: "), 0)!!
        val entry = block.entries[0]
        assertTrue(entry.emptyDef)
        assertEquals("", entry.joined)
        assertEquals(Definite2Mark2.ASSUMED, entry.mark)
        assertTrue(block.issues.contains("empty-def@0"))
    }

    /** 边界：续行仅有缩进空白，释义为空，空释义标注成立。 */
    @Test
    fun emptyContinuationDef() {
        val block = DefKernel2.parseBlock(listOf("天牛", "  "), 0)!!
        assertTrue(block.entries[0].emptyDef)
        assertEquals(1, block.entries[0].definition.size)
    }

    /** 推定：续行缩进 3 空格不能被单位 2 整除，残差记 ASSUMED。 */
    @Test
    fun continuationResidualAssumed() {
        val block = DefKernel2.parseBlock(listOf("天牛", "   三空格续行"), 0)!!
        assertEquals(Definite2Mark2.ASSUMED, block.entries[0].mark)
    }

    /** 正例：块内两条内联条目顺序入账。 */
    @Test
    fun twoEntriesInBlock() {
        val block = DefKernel2.parseBlock(listOf("甲: 释义甲", "乙: 释义乙"), 0)!!
        assertEquals(2, block.entries.size)
        assertEquals("甲", block.entries[0].term)
        assertEquals("乙", block.entries[1].term)
        assertTrue(block.entries.all { it.inline })
    }

    /** 边界：释义内含第二个冒号，只按首个冒号切分，释义原样保留。 */
    @Test
    fun multipleColonsDefKept() {
        val block = DefKernel2.parseBlock(listOf("作者: 鲁迅: 周树人"), 0)!!
        assertEquals("作者", block.entries[0].term)
        assertEquals("鲁迅: 周树人", block.entries[0].joined)
    }

    /** 边界：块外普通段落触发边界收口，段落计非条目行。 */
    @Test
    fun boundaryStopsAtPlain() {
        val scan = DefKernel2.scan(listOf("甲: 释义", "普通段落"))
        assertEquals(1, scan.blocks.size)
        assertEquals(1, scan.blocks[0].entries.size)
        assertEquals(1, scan.nonEntryLines)
    }

    /** 正例：两行形态条目后接内联条目，两种形态同块并存。 */
    @Test
    fun twoLineThenInlineEntry() {
        val block = DefKernel2.parseBlock(listOf("天牛", "  鞘翅目", "甲虫: 甲壳虫"), 0)!!
        assertEquals(2, block.entries.size)
        assertFalse(block.entries[0].inline)
        assertTrue(block.entries[1].inline)
        assertEquals("甲虫", block.entries[1].term)
    }

    /** 非法：冒号前术语为空，判 INVALID。 */
    @Test
    fun blankTermInvalid() {
        val block = DefKernel2.parseBlock(listOf(": 释义"), 0)!!
        assertEquals("", block.entries[0].term)
        assertEquals(Definite2Mark2.INVALID, block.mark)
    }

    /** 钳制：续行缩进 6 空格（层级 3）收回为 1 层，标 CLAMPED。 */
    @Test
    fun continuationDeepClamped() {
        val block = DefKernel2.parseBlock(listOf("天牛", "      深续行"), 0)!!
        val entry = block.entries[0]
        assertEquals(1, entry.level)
        assertEquals(Definite2Mark2.CLAMPED, entry.mark)
        assertTrue(block.issues.contains("level-clamp@0"))
    }

    /** 正例：段落隔开两个定义块分别入账。 */
    @Test
    fun scanTwoBlocks() {
        val scan = DefKernel2.scan(listOf("甲: 释义甲", "段落", "乙: 释义乙"))
        assertEquals(2, scan.blocks.size)
        assertEquals("甲", scan.blocks[0].entries[0].term)
        assertEquals("乙", scan.blocks[1].entries[0].term)
        assertEquals(1, scan.nonEntryLines)
    }

    /** 计数：累加器对账轮次 / 块数 / 条目数 / 内联与非法分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val plain = DefKernel2.parseBlock(listOf("甲: 释义甲", "乙: 释义乙"), 0)!!
        val invalid = DefKernel2.parseBlock(listOf(": 释义"), 0)!!
        val recorder = Definite2Stats2Recorder()
        recorder.record(plain)
        recorder.record(invalid)
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(2, snap.blockCount)
        assertEquals(3, snap.entryCount)
        assertEquals(0, snap.emptyDefCount)
        assertEquals(0, snap.continuationCount)
        assertEquals(3, snap.inlineCount)
        assertEquals(0, snap.nestedCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Definite2Stats2.Empty.rounds)
        assertEquals(0, Definite2Stats2.Empty.invalidCount)
    }
}
