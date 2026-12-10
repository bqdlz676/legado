package io.legado.app.core.a2.packx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * packx2 三包件（Chunker / Verifier / PackStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件口径：按大小切块并给索引表，末块取余量；空资源返空标 emptyInput；
 * 块号越界收敛到最近一端并标 clamped；CRC 不一致标 corrupt 不中断，缺块标 missing 入清单；
 * 统计分项计数与平均块大小对账。
 */
class PackX2Test {

    /** 正常：非整除长度切出四块，末块取余量。 */
    @Test
    fun splitUnevenLength() {
        val result = Chunker.split(1000L, chunkSize = 300)
        assertFalse(result.emptyInput)
        assertEquals(4, result.chunks.size)
        assertEquals(300, result.chunks[0].length)
        assertEquals(300, result.chunks[1].length)
        assertEquals(300, result.chunks[2].length)
        assertEquals(100, result.chunks[3].length)
    }

    /** 正常：块偏移顺序递增，与块长衔接。 */
    @Test
    fun splitOffsetsSequential() {
        val result = Chunker.split(700L, chunkSize = 300)
        assertEquals(0L, result.chunks[0].offset)
        assertEquals(300L, result.chunks[1].offset)
        assertEquals(600L, result.chunks[2].offset)
    }

    /** 边界：整除长度末块仍为整块，不多切零长块。 */
    @Test
    fun splitExactMultiple() {
        val result = Chunker.split(900L, chunkSize = 300)
        assertEquals(3, result.chunks.size)
        assertEquals(300, result.chunks[2].length)
    }

    /** 非法输入：长度为 0 返空表并标 emptyInput。 */
    @Test
    fun zeroLengthIsEmptyInput() {
        val result = Chunker.split(0L)
        assertTrue(result.emptyInput)
        assertTrue(result.chunks.isEmpty())
    }

    /** 非法输入：负长度同样判空，不伪造块。 */
    @Test
    fun negativeLengthIsEmptyInput() {
        val result = Chunker.split(-5L)
        assertTrue(result.emptyInput)
    }

    /** 非法输入：块大小 ≤0 回退默认值，仍能正常切块。 */
    @Test
    fun zeroChunkSizeFallsBackToDefault() {
        val result = Chunker.split(100L, chunkSize = 0)
        assertFalse(result.emptyInput)
        assertEquals(1, result.chunks.size)
        assertEquals(100, result.chunks[0].length)
    }

    /** 正常：块号在范围内取到对应块，clamped 为假。 */
    @Test
    fun inRangeChunkNotClamped() {
        val result = Chunker.split(600L, chunkSize = 300)
        val chunk = Chunker.at(result, 1)
        assertEquals(1, chunk?.index)
        assertFalse(chunk?.clamped!!)
    }

    /** 边界：块号小于 0 收敛到首块并标 clamped。 */
    @Test
    fun negativeIndexClampsToFirst() {
        val result = Chunker.split(600L, chunkSize = 300)
        val chunk = Chunker.at(result, -3)
        assertEquals(0, chunk?.index)
        assertTrue(chunk?.clamped!!)
    }

    /** 边界：块号超上限收敛到末块并标 clamped。 */
    @Test
    fun overIndexClampsToLast() {
        val result = Chunker.split(600L, chunkSize = 300)
        val chunk = Chunker.at(result, 99)
        assertEquals(1, chunk?.index)
        assertTrue(chunk?.clamped!!)
    }

    /** 边界：空资源取块返 null，由上层走 emptyInput 分支。 */
    @Test
    fun chunkAtEmptyResultIsNull() {
        val result = Chunker.split(0L)
        assertNull(Chunker.at(result, 0))
    }

    /** 正常：CRC32 标准向量 "123456789" 得已知值，算法可回源对账。 */
    @Test
    fun crc32KnownVector() {
        val bytes = "123456789".map { it.code }
        assertEquals(0xCBF43926L, Verifier.crc32(bytes))
    }

    /** 正常：CRC 一致判通过，不标 corrupt 也不标 missing。 */
    @Test
    fun matchingCrcIsClean() {
        val bytes = listOf(1, 2, 3)
        val expected = Verifier.crc32(bytes)
        val verification = Verifier.verify(0, expected, bytes)
        assertFalse(verification.corrupt)
        assertFalse(verification.missing)
    }

    /** 边界：CRC 不一致标 corrupt，只标记不中断。 */
    @Test
    fun mismatchCrcIsCorrupt() {
        val verification = Verifier.verify(1, expectedCrc = 12345L, bytes = listOf(9, 8, 7))
        assertTrue(verification.corrupt)
        assertFalse(verification.missing)
    }

    /** 非法输入：块体缺失标 missing，实际 CRC 记 0。 */
    @Test
    fun missingBytesIsMissing() {
        val verification = Verifier.verify(2, expectedCrc = 1L, bytes = null)
        assertTrue(verification.missing)
        assertFalse(verification.corrupt)
        assertEquals(0L, verification.actualCrc)
    }

    /** 正常：清单汇总缺块号与两类计数，顺序与入参一致。 */
    @Test
    fun summarizeCollectsMissingAndCorrupt() {
        val results = listOf(
            Verifier.verify(0, 1L, null),
            Verifier.verify(1, 2L, listOf(1)),
            Verifier.verify(2, 3L, null),
        )
        val manifest = Verifier.summarize(results)
        assertEquals(listOf(0, 2), manifest.missing)
        assertEquals(2L, manifest.missingCount)
        assertEquals(1L, manifest.corruptCount)
    }

    /** 正常：混合记录后块数、clamped、corrupt、missing、emptyInput 计数对账。 */
    @Test
    fun statsCountAllMarkers() {
        val recorder = PackStatsRecorder()
        val result = Chunker.split(600L, chunkSize = 300)
        result.chunks.forEach { recorder.recordChunk(it) }
        recorder.recordChunk(Chunker.at(result, -1)!!)
        recorder.recordVerification(Verifier.verify(0, 1L, null))
        recorder.recordVerification(Verifier.verify(1, 2L, listOf(1)))
        recorder.recordEmptyInput()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.chunks)
        assertEquals(1L, stats.clamped)
        assertEquals(1L, stats.missing)
        assertEquals(1L, stats.corrupt)
        assertEquals(1L, stats.emptyInput)
    }

    /** 正常：平均块大小等于长度总和除以块数。 */
    @Test
    fun statsAverageChunkSize() {
        val recorder = PackStatsRecorder()
        recorder.recordChunk(Chunk(0, 0, 20, false))
        recorder.recordChunk(Chunk(1, 20, 40, false))
        assertEquals(30.0, recorder.snapshot().avgChunkSize, 1e-9)
    }

    /** 边界：空累加器快照各项归零，平均块大小不除零。 */
    @Test
    fun emptyStatsIsZero() {
        val stats = PackStatsRecorder().snapshot()
        assertEquals(0L, stats.chunks)
        assertEquals(0.0, stats.avgChunkSize, 1e-9)
        assertEquals(PackStats.Empty, stats)
    }
}
