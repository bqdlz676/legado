package io.legado.app.core.a2.huff2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * huff2 三件（Huffman2 / Model / Huff2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：频次建树；左 0 右 1；同频次按最小符号兜底；前缀无歧义自校验；
 * 编解码往返；空表 / 负频次 INVALID；未知符号截断 INVALID；尾串残缺 CLAMPED。
 */
class Huff2Test {

    /** 正例：A5 B2 C1 D1 码表 A=1, B=00, C=010, D=011。 */
    @Test
    fun buildCodeTableDeterministic() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val by = tree.codeTable.associate { it.symbol to it.code }
        assertEquals("1", by["A"])
        assertEquals("00", by["B"])
        assertEquals("010", by["C"])
        assertEquals("011", by["D"])
        assertEquals(4, tree.leafCount)
    }

    /** 正例：生成码表前缀无歧义自校验通过。 */
    @Test
    fun builtTablePrefixFree() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val check = Huffman2.prefixFreeCheck(tree.codeTable)
        assertTrue(check.prefixFree)
        assertTrue(check.violators.isEmpty())
    }

    /** 正例：编码 A B C D 得位串 100010011。 */
    @Test
    fun encodeRoundTripBits() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val encoded = Huffman2.encode(tree, listOf("A", "B", "C", "D"))
        assertEquals("100010011", encoded.bits)
        assertEquals(4, encoded.encodedCount)
        val decoded = Huffman2.decode(tree, encoded.bits)
        assertEquals(listOf("A", "B", "C", "D"), decoded.symbols)
        assertEquals(4, decoded.decodedCount)
    }

    /** 正例：单符号退化，码 0；三连编码解码往返。 */
    @Test
    fun singleSymbolDegenerate() {
        val tree = Huffman2.build(mapOf("A" to 7))
        assertEquals(HuffMark2.ASSUMED, tree.mark)
        assertEquals("0", tree.codeTable.first().code)
        val encoded = Huffman2.encode(tree, listOf("A", "A", "A"))
        assertEquals("000", encoded.bits)
        val decoded = Huffman2.decode(tree, encoded.bits)
        assertEquals(listOf("A", "A", "A"), decoded.symbols)
    }

    /** 正例：频次随码表保留，A 频次 5。 */
    @Test
    fun frequencyPreserved() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val a = tree.codeTable.first { it.symbol == "A" }
        assertEquals(5, a.freq)
    }

    /** 正例：码长随频次不降：A 1 ≤ B 2 ≤ C 3 = D 3。 */
    @Test
    fun codeLengthMonotonic() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val len = tree.codeTable.associate { it.symbol to it.code.length }
        assertTrue(len.getValue("A") <= len.getValue("B"))
        assertTrue(len.getValue("B") <= len.getValue("C"))
        assertEquals(len.getValue("C"), len.getValue("D"))
    }

    /** 边界：重复序列 ABAB 往返一致。 */
    @Test
    fun repeatedSequenceRoundTrip() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val encoded = Huffman2.encode(tree, listOf("A", "B", "A", "B"))
        assertEquals("100100", encoded.bits)
        val decoded = Huffman2.decode(tree, encoded.bits)
        assertEquals(listOf("A", "B", "A", "B"), decoded.symbols)
    }

    /** 边界：零频次符号仍保留进码表，叶子数 2。 */
    @Test
    fun zeroFrequencySymbolRetained() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 0))
        assertEquals(2, tree.leafCount)
        assertEquals(setOf("A", "B"), tree.codeTable.map { it.symbol }.toSet())
    }

    /** 边界：自校验能抓住前缀冲突码 0 与 01。 */
    @Test
    fun prefixViolatorDetected() {
        val table = listOf(
            HuffCode2("X", 1, "0", HuffMark2.PLAIN),
            HuffCode2("Y", 1, "01", HuffMark2.PLAIN),
        )
        val check = Huffman2.prefixFreeCheck(table)
        assertFalse(check.prefixFree)
        assertEquals(1, check.violators.size)
    }

    /** 非法：空频次表回 INVALID 空树。 */
    @Test
    fun emptyFrequencyInvalid() {
        val tree = Huffman2.build(emptyMap())
        assertEquals(HuffMark2.INVALID, tree.mark)
        assertNull(tree.root)
        assertTrue(tree.codeTable.isEmpty())
    }

    /** 非法：负频次回 INVALID 空树。 */
    @Test
    fun negativeFrequencyInvalid() {
        val tree = Huffman2.build(mapOf("A" to -1))
        assertEquals(HuffMark2.INVALID, tree.mark)
        assertNull(tree.root)
    }

    /** 非法：编码遇未知符号截断，已编码部分保留，标 INVALID。 */
    @Test
    fun encodeUnknownSymbolInvalid() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val encoded = Huffman2.encode(tree, listOf("A", "Z"))
        assertEquals(HuffMark2.INVALID, encoded.mark)
        assertEquals("1", encoded.bits)
        assertEquals(1, encoded.encodedCount)
    }

    /** 非法：位串含非法字符回 INVALID。 */
    @Test
    fun decodeIllegalCharInvalid() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val decoded = Huffman2.decode(tree, "102")
        assertEquals(HuffMark2.INVALID, decoded.mark)
        assertTrue(decoded.symbols.isEmpty())
    }

    /** 边界：尾串残缺标 CLAMPED，回已完整解出的符号。 */
    @Test
    fun incompleteTailClamped() {
        val tree = Huffman2.build(mapOf("A" to 5, "B" to 2, "C" to 1, "D" to 1))
        val decoded = Huffman2.decode(tree, "10")
        assertEquals(HuffMark2.CLAMPED, decoded.mark)
        assertEquals(listOf("A"), decoded.symbols)
    }

    /** 统计：快照三态分桶对账；Empty 基线全零。 */
    @Test
    fun statsSnapshotBuckets() {
        val recorder = Huff2Stats2Recorder()
        recorder.recordBuild(HuffMark2.PLAIN)
        recorder.recordEncode(HuffMark2.PLAIN)
        recorder.recordDecode(HuffMark2.CLAMPED)
        recorder.recordValidate(HuffMark2.PLAIN)
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(1, snap.buildCount)
        assertEquals(1, snap.encodeCount)
        assertEquals(1, snap.decodeCount)
        assertEquals(1, snap.validateCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, Huff2Stats2.Empty.rounds)
        assertEquals(0, Huff2Stats2.Empty.invalidCount)
    }
}
