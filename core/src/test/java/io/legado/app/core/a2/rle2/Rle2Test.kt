package io.legado.app.core.a2.rle2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rle2 三件（Rle2 游程编解 / DictComp2 字典替换 + CompressStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：游程对 (count, value) 落盘；单段上限 255 超长拆分；
 * 字典频次阈值 2、ESC=0xFF 预留；压缩率 = 压缩后 / 原始，不可压显式标位；
 * 空输入 ASSUMED、坏流 INVALID、字典截断 CLAMPED。固定期望值由手工编码格式回算。
 */
class Rle2Test {

    // —— 正例：RLE 游程 ——

    /** 正例：三段游程 41×3、42×2、43×1，分析值与计数逐项对账。 */
    @Test
    fun rlePlainRuns() {
        val bytes = byteArrayOf(0x41, 0x41, 0x41, 0x42, 0x42, 0x43)
        val runs = Rle2.analyze(bytes)
        assertEquals(3, runs.size)
        assertEquals(0x41.toByte(), runs[0].value)
        assertEquals(3, runs[0].count)
        assertEquals(0x42.toByte(), runs[1].value)
        assertEquals(2, runs[1].count)
        assertEquals(0x43.toByte(), runs[2].value)
        assertEquals(1, runs[2].count)
        assertTrue(runs.all { it.mark == CompMark2.PLAIN })
    }

    /** 正例：8 个重复字节压成一对 (08,41)，压缩率 0.25，可压。 */
    @Test
    fun rleCompressedSizeRepeated() {
        val bytes = ByteArray(8) { 0x41 }
        val out = Rle2.encode(bytes)
        assertEquals("RLE", out.kind)
        assertEquals(8, out.originalSize)
        assertEquals(2, out.compressedSize)
        assertArrayEquals(byteArrayOf(0x08, 0x41), out.bytes)
        assertEquals(0.25, out.ratio, 1e-9)
        assertTrue(out.compressible)
        assertEquals(CompMark2.PLAIN, out.mark)
    }

    /** 正例：混合字节串 RLE 编解回环，还原串与原始逐字节一致。 */
    @Test
    fun rleDecodeRestoresMixed() {
        val original = byteArrayOf(0x41, 0x41, 0x41, 0x42, 0x42, 0x43, 0x43, 0x43, 0x43)
        val encoded = Rle2.encode(original)
        val decoded = Rle2.decode(encoded.bytes)
        assertEquals(CompMark2.PLAIN, decoded.mark)
        assertArrayEquals(original, decoded.restored)
        assertEquals(3, decoded.runs.size)
    }

    /** 边界：300 个重复字节拆成 255 + 45 两段续接，还原长度 300。 */
    @Test
    fun longRunSplitIntoChunks() {
        val bytes = ByteArray(300) { 0x77 }
        val encoded = Rle2.encode(bytes)
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0x77, 0x2D, 0x77), encoded.bytes)
        val decoded = Rle2.decode(encoded.bytes)
        assertEquals(2, decoded.runs.size)
        assertEquals(255, decoded.runs[0].count)
        assertEquals(45, decoded.runs[1].count)
        assertEquals(300, decoded.restored.size)
        assertArrayEquals(bytes, decoded.restored)
    }

    // —— 正例：字典替换 ——

    /** 正例：高频字节 0x41 入字典为 token 0，解压回环还原原始串。 */
    @Test
    fun dictPlainTokenReplace() {
        val original = byteArrayOf(0x41, 0x41, 0x42, 0x41, 0x41, 0x43)
        val out = DictComp2.compress(original)
        assertEquals("DICT", out.kind)
        assertEquals(CompMark2.PLAIN, out.mark)
        assertArrayEquals(original, DictComp2.decompress(out.bytes))
    }

    /** 正例：两个高频字节入字典，低频字节走转义，回环一致。 */
    @Test
    fun dictRoundtripMixed() {
        val original = byteArrayOf(0xAA.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xBB.toByte())
        val out = DictComp2.compress(original)
        assertEquals(CompMark2.PLAIN, out.mark)
        assertArrayEquals(original, DictComp2.decompress(out.bytes))
    }

    /** 正例：紧凑重复数据可压；八个互异单次字节字典替换后反而变大，标不可压。 */
    @Test
    fun dictCompressibleFlag() {
        val repeated = ByteArray(10) { 0x55 }
        assertTrue(DictComp2.compress(repeated).compressible)

        val distinct = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08)
        val out = DictComp2.compress(distinct)
        assertFalse(out.compressible)
        assertTrue(out.compressedSize > out.originalSize)
        assertArrayEquals(distinct, DictComp2.decompress(out.bytes))
    }

    /** 正例：游程分析相邻不同字节各成一段，值与计数对账。 */
    @Test
    fun analyzeRunsConcreteValues() {
        val runs = Rle2.analyze(byteArrayOf(0x01, 0x01, 0x02))
        assertEquals(2, runs.size)
        assertEquals(0x01.toByte(), runs[0].value)
        assertEquals(2, runs[0].count)
        assertEquals(0x02.toByte(), runs[1].value)
        assertEquals(1, runs[1].count)
    }

    // —— 边界：单段与累加器 ——

    /** 边界：单字节串编码为一对 (01,value)，体积翻倍，不可压。 */
    @Test
    fun rleSingleByte() {
        val out = Rle2.encode(byteArrayOf(0x7A))
        assertEquals(2, out.compressedSize)
        assertEquals(2.0, out.ratio, 1e-9)
        assertFalse(out.compressible)
        assertArrayEquals(byteArrayOf(0x01, 0x7A), out.bytes)
    }

    /** 边界：恰为 255 个重复字节只落一段，计数字节 0xFF。 */
    @Test
    fun runBoundaryTwoHundredFiftyFive() {
        val bytes = ByteArray(255) { 0x77 }
        val encoded = Rle2.encode(bytes)
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0x77), encoded.bytes)
        val decoded = Rle2.decode(encoded.bytes)
        assertEquals(1, decoded.runs.size)
        assertEquals(255, decoded.runs[0].count)
    }

    /** 边界：累加器对账轮次 / RLE 字节 / 字典字节 / 游程 / 命中 / 三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = CompressStats2Recorder()
        recorder.recordRle(CompressOut2("RLE", byteArrayOf(0x02, 0x41), 6, 2, 1.0 / 3, true, CompMark2.PLAIN), 3)
        recorder.recordDict(CompressOut2("DICT", byteArrayOf(0x01), 6, 3, 0.5, false, CompMark2.CLAMPED), 4)
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(6, snap.rleBytes)
        assertEquals(6, snap.dictBytes)
        assertEquals(3, snap.runCount)
        assertEquals(4, snap.tokenCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(CompressStats2.Empty, CompressStats2Recorder().snapshot())
    }

    // —— 非法：空输入与坏流 ——

    /** 非法：空字节串压缩标 ASSUMED，空结构、不可压、压缩率基线 1.0。 */
    @Test
    fun rleEmptyInputAssumed() {
        val out = Rle2.encode(ByteArray(0))
        assertEquals(CompMark2.ASSUMED, out.mark)
        assertEquals(0, out.originalSize)
        assertEquals(0, out.compressedSize)
        assertEquals(1.0, out.ratio, 1e-9)
        assertFalse(out.compressible)
        assertArrayEquals(ByteArray(0), out.bytes)
    }

    /** 非法：奇数长度 RLE 流判 INVALID，还原为空列表空串。 */
    @Test
    fun rleDecodeOddLengthInvalid() {
        val decoded = Rle2.decode(byteArrayOf(0x02, 0x41, 0x99.toByte()))
        assertEquals(CompMark2.INVALID, decoded.mark)
        assertEquals(0, decoded.runs.size)
        assertEquals(0, decoded.restored.size)
    }

    /** 非法：零计数游程跳过并把整批复文号标 INVALID，其余游程照常还原。 */
    @Test
    fun rleDecodeZeroCountInvalid() {
        val decoded = Rle2.decode(byteArrayOf(0x00, 0x41, 0x03, 0x42))
        assertEquals(CompMark2.INVALID, decoded.mark)
        assertEquals(1, decoded.runs.size)
        assertEquals(0x42.toByte(), decoded.runs[0].value)
        assertEquals(3, decoded.runs[0].count)
        assertArrayEquals(byteArrayOf(0x42, 0x42, 0x42), decoded.restored)
    }

    /** 非法：字典空输入 ASSUMED；解压空串返空；转义符缺尾字节就地截断不崩。 */
    @Test
    fun dictEmptyAssumedAndDecompressGuard() {
        val empty = DictComp2.compress(ByteArray(0))
        assertEquals(CompMark2.ASSUMED, empty.mark)
        assertArrayEquals(ByteArray(0), DictComp2.decompress(ByteArray(0)))

        val malformed = byteArrayOf(0x01, 0x41, 0xFF.toByte())
        val guarded = DictComp2.decompress(malformed)
        assertEquals(0, guarded.size)
    }
}
