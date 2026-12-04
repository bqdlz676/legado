package io.legado.app.core.text.layout.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入分块、进度、续跑、编码探测与统计快照单测。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包；每条用例标注对应覆盖点。
 */
class ImporterKernelTest {

    /** ① endByte < startByte 判 invalid，跳过不进队列。 */
    @Test
    fun `invalid range is tagged invalid and skipped`() {
        val chunks = Chunk.plan(0, 100, 50)
        assertEquals(1, chunks.size)
        val chunk = chunks.first()
        assertTrue(Chunk.Tag.INVALID in chunk.tags)
        assertFalse(chunk.isValid)
    }

    /** ② endByte == startByte 标 emptyChunk，保留但不参与进度。 */
    @Test
    fun `equal bounds tagged emptyChunk`() {
        val chunks = Chunk.plan(1, 80, 80)
        assertEquals(1, chunks.size)
        val chunk = chunks.first()
        assertTrue(Chunk.Tag.EMPTY_CHUNK in chunk.tags)
        assertTrue(chunk.isEmptyChunk)
        assertEquals(0L, chunk.size)
    }

    /** ③ 超上限块拆成多块，各块标 resplit，首尾区间闭合。 */
    @Test
    fun `oversized chunk resplit into multiple pieces`() {
        val chunks = Chunk.plan(0, 0, 3000, maxChunkBytes = 1024L)
        assertTrue(chunks.size > 1)
        chunks.forEach { assertTrue(Chunk.Tag.RESPLIT in it.tags) }
        assertEquals(0L, chunks.first().startByte)
        assertEquals(3000L, chunks.last().endByte)
    }

    /** ④ totalBytes ≤0 判 invalid，返 emptySource，读数归零不卡开头。 */
    @Test
    fun `non positive total bytes is emptySource`() {
        val progress = Progress.of(0, 5, 2)
        assertTrue(Progress.Tag.EMPTY_SOURCE in progress.tags)
        assertFalse(progress.isValid)
        assertEquals(0L, progress.doneBytes)
        assertEquals(0, progress.parsedChapters)
    }

    /** ⑤ doneBytes 超总长钳到总长标 clamped；小于 0 归 0 标 assumed。 */
    @Test
    fun `done bytes clamped to total and negative assumed zero`() {
        val over = Progress.of(100, 150, 3)
        assertTrue(Progress.Tag.CLAMPED in over.tags)
        assertEquals(100L, over.doneBytes)

        val under = Progress.of(100, -5, 3)
        assertTrue(Progress.Tag.ASSUMED in under.tags)
        assertEquals(0L, under.doneBytes)
    }

    /** ⑥ 重试未超限标 retried，仍从同一块继续。 */
    @Test
    fun `retry under cap stays on same block tagged retried`() {
        val state = ResumeState.fail(breakpointBlock = 2, completedBlocks = listOf(0, 1),
            retryCount = 0, totalBlocks = 5)
        assertTrue(ResumeState.Tag.RETRIED in state.tags)
        assertEquals(2, state.nextBlock)
        assertEquals(1, state.retryCount)
    }

    /** ⑦ 超上限标 aborted，已完成块清单原样带回，不整本重来。 */
    @Test
    fun `retry over cap aborts and keeps completed blocks`() {
        val done = listOf(0, 1, 2)
        val state = ResumeState.fail(breakpointBlock = 3, completedBlocks = done,
            retryCount = 3, totalBlocks = 5)
        assertTrue(ResumeState.Tag.ABORTED in state.tags)
        assertEquals(done, state.completedBlocks)
        assertEquals(3, state.nextBlock)
    }

    /** ⑧ 断点块号越界判 invalid，从 0 开始标 restart。 */
    @Test
    fun `out of bounds breakpoint restarts from zero`() {
        val state = ResumeState.fail(breakpointBlock = 9, completedBlocks = listOf(0),
            retryCount = 0, totalBlocks = 5)
        assertTrue(ResumeState.Tag.RESTART in state.tags)
        assertEquals(0, state.nextBlock)
        assertTrue(state.completedBlocks.isEmpty())
    }

    /** ⑨ 置信度 <60 回落 utf8 标 lowConfidence。 */
    @Test
    fun `low confidence falls back to utf8`() {
        val probe = CharsetProbe.probe("gbk", sampleSize = 64, rawConfidence = 40)
        assertEquals(CharsetProbe.Charset.UTF8, probe.charset)
        assertTrue(CharsetProbe.Tag.LOW_CONFIDENCE in probe.tags)
    }

    /** ⑩ 未知编码名标 unknownName 并标 assumed；零样本标 noSample。 */
    @Test
    fun `unknown name assumed and empty sample noSample`() {
        val unknown = CharsetProbe.probe("rot13", sampleSize = 32, rawConfidence = 90)
        assertTrue(CharsetProbe.Tag.UNKNOWN_NAME in unknown.tags)
        assertTrue(CharsetProbe.Tag.ASSUMED in unknown.tags)
        assertEquals(CharsetProbe.Charset.UTF8, unknown.charset)

        val empty = CharsetProbe.probe("gbk", sampleSize = 0, rawConfidence = 90)
        assertTrue(CharsetProbe.Tag.NO_SAMPLE in empty.tags)
        assertEquals(0, empty.confidence)
    }

    /** ⑪ 统计计数与输入一致；Empty 快照全部归零。 */
    @Test
    fun `stats match inputs and empty snapshot is zeroed`() {
        val chunks = buildList {
            addAll(Chunk.plan(0, 0, 200, maxChunkBytes = 100L))
            addAll(Chunk.plan(1, 50, 50))
            addAll(Chunk.plan(2, 90, 10))
        }
        val progress = Progress.of(totalBytes = 200, doneBytes = 250, parsedChapters = 2)
        val resume = ResumeState.fail(breakpointBlock = 1, completedBlocks = listOf(0),
            retryCount = 1, totalBlocks = 3)
        val probes = listOf(
            CharsetProbe.probe("gbk", sampleSize = 40, rawConfidence = 80),
            CharsetProbe.probe("rot13", sampleSize = 20, rawConfidence = 30),
        )
        val stats = ImportStats.of(chunks, progress, resume, probes)

        assertEquals(4, stats.chunkCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.emptyChunkCount)
        assertEquals(2, stats.resplitCount)
        assertEquals(0, stats.emptySourceCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.retriedCount)
        assertEquals(0, stats.abortedCount)
        assertEquals(0, stats.restartCount)
        assertEquals(1, stats.lowConfidenceCount)
        assertEquals(1, stats.unknownNameCount)
        assertEquals(0, stats.noSampleCount)
        assertEquals(50L, stats.avgChunkBytes)
        assertEquals(2, stats.totalRetries)
        assertEquals(1.0, stats.doneRatio, 1e-9)

        assertEquals(0, ImportStats.Empty.chunkCount)
        assertEquals(0, ImportStats.Empty.invalidCount)
        assertEquals(0, ImportStats.Empty.totalRetries)
        assertEquals(0L, ImportStats.Empty.avgChunkBytes)
        assertEquals(0.0, ImportStats.Empty.doneRatio, 1e-9)
    }
}
