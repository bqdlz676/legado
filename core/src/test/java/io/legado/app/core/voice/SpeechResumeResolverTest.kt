package io.legado.app.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpeechResumeResolver] 朗读断点续播定位与失败重试裁决单测（纯 JVM，只用 org.junit，
 * 不引平台 / UI 类型）。断言落到块号、块内起点、回退句数、重试档、是否书末；每条标注
 * 「改坏哪条规则会让它红」。
 */
class SpeechResumeResolverTest {

    /** 按块内句子数造块列表；firstSentence 按累计句数对齐。 */
    private fun chunks(vararg counts: Int, chapter: Int = 0): List<SpeechChunkInfo> {
        var acc = 0
        return counts.mapIndexed { i, c ->
            val info = SpeechChunkInfo(
                blockIndex = i,
                firstSentence = acc,
                sentenceCount = c,
                chapterIndex = chapter,
            )
            acc += c
            info
        }
    }

    /** 取 Normal 分支；非 Normal 直接红，避免空断言冒充通过。 */
    private fun normal(outcome: SpeechResumeOutcome): SpeechResumeOutcome.Normal {
        assertTrue(outcome is SpeechResumeOutcome.Normal)
        return outcome as SpeechResumeOutcome.Normal
    }

    /** 快捷入口：对齐生产件 [SpeechResumeResolver.resolve]。 */
    private fun resolve(request: SpeechResumeRequest): SpeechResumeOutcome =
        SpeechResumeResolver.resolve(request)

    private fun request(
        chunks: List<SpeechChunkInfo>,
        block: Int,
        sentence: Int,
        reason: InterruptReason,
        manualBacktracked: Boolean = false,
        sessionRetries: Int = 0,
        blockFailures: Int = 0,
        fingerprintMismatch: Boolean = false,
        secondary: Set<InterruptReason> = emptySet(),
    ) = SpeechResumeRequest(
        chunks = chunks,
        currentBlock = block,
        currentSentenceInBlock = sentence,
        reason = reason,
        manualBacktracked = manualBacktracked,
        sessionRetryCount = sessionRetries,
        blockFailures = blockFailures,
        fingerprintMismatch = fingerprintMismatch,
        secondaryReasons = secondary,
    )

    // ---- 主路径：生命周期中断 ----

    @Test
    fun `暂停续播原落点不重读已完成句子`() {
        // 红点：暂停被误判成错误回退一句，或落点前移，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 1, sentence = 2, reason = InterruptReason.Pause)))
        assertEquals(1, out.position.blockIndex)
        assertEquals(2, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
        assertTrue(out.retry is RetryDecision.Immediate)
        assertFalse(out.endOfBook)
    }

    @Test
    fun `切后台回前台原落点续播`() {
        // 红点：后台返回被当成崩溃重读到块首，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 0, sentence = 1, reason = InterruptReason.Background)))
        assertEquals(0, out.position.blockIndex)
        assertEquals(1, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
        assertTrue(out.retry is RetryDecision.Immediate)
    }

    @Test
    fun `当前块读完暂停推进下一块句首`() {
        // 红点：块读完仍停在句号 == 句子数的越界位，或回读当前块，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 0, sentence = 3, reason = InterruptReason.Pause)))
        assertEquals(1, out.position.blockIndex)
        assertEquals(0, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
        assertFalse(out.endOfBook)
    }

    @Test
    fun `最后一块读完暂停判书末不再给下一块`() {
        // 红点：书末仍算出下一块号，或 endOfBook 漏标，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3), block = 0, sentence = 3, reason = InterruptReason.Pause)))
        assertEquals(0, out.position.blockIndex)
        assertEquals(3, out.position.sentenceInBlock)
        assertTrue(out.endOfBook)
    }

    // ---- 主路径：错误中断与重试档 ----

    @Test
    fun `引擎错误回退一句重读`() {
        // 红点：错误不回退半句直接跳下一句，或回退句数记 0，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 1, sentence = 2, reason = InterruptReason.EngineError)))
        assertEquals(1, out.position.blockIndex)
        assertEquals(1, out.position.sentenceInBlock)
        assertEquals(1, out.position.backtrackSentences)
        assertTrue(out.retry is RetryDecision.Immediate)
    }

    @Test
    fun `网络错误同样回退一句重读`() {
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 0, sentence = 2, reason = InterruptReason.NetworkError)))
        assertEquals(0, out.position.blockIndex)
        assertEquals(1, out.position.sentenceInBlock)
        assertEquals(1, out.position.backtrackSentences)
    }

    @Test
    fun `用户已手动回退错误时不再二次回退`() {
        // 红点：手动回退后又自动回退一句，重复读同一句，本断言红。
        val out = normal(SpeechResumeResolver.resolve(
            request(chunks(3, 4), block = 1, sentence = 1, reason = InterruptReason.EngineError, manualBacktracked = true),
        ))
        assertEquals(1, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
    }

    @Test
    fun `错误落在块内首句退回上一块末句`() {
        // 红点：块首句失败不回上一块，留在空句首造成重复空读，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 1, sentence = 0, reason = InterruptReason.EngineError)))
        assertEquals(0, out.position.blockIndex)
        assertEquals(2, out.position.sentenceInBlock)
        assertEquals(1, out.position.backtrackSentences)
    }

    @Test
    fun `失败两次走退避档延迟为基数翻倍`() {
        // 红点：第二次失败仍立即重试，或退避时长算错，本断言红。
        val out = normal(SpeechResumeResolver.resolve(
            request(chunks(3, 4), block = 0, sentence = 1, reason = InterruptReason.EngineError, blockFailures = 2),
        ))
        val backoff = out.retry as RetryDecision.BackoffMs
        assertEquals(1_000L, backoff.delayMs)
    }

    @Test
    fun `同块连续失败三次换下一块并留痕`() {
        // 红点：达上限仍在原块重试，或 SkipNextBlock 不带留痕，本断言红。
        val out = normal(SpeechResumeResolver.resolve(
            request(chunks(3, 4, 5), block = 1, sentence = 1, reason = InterruptReason.EngineError, blockFailures = 3),
        ))
        val skip = out.retry as RetryDecision.SkipNextBlock
        assertEquals(1, skip.fromBlock)
        assertEquals(2, skip.nextBlock)
        assertEquals(2, out.position.blockIndex)
        assertEquals(0, out.position.sentenceInBlock)
        assertTrue(skip.trace.isNotEmpty())
    }

    @Test
    fun `同块失败三次且无下一块判书末放弃提示`() {
        val out = normal(SpeechResumeResolver.resolve(
            request(chunks(3, 4), block = 1, sentence = 1, reason = InterruptReason.EngineError, blockFailures = 3),
        ))
        assertTrue(out.endOfBook)
        assertTrue(out.retry is RetryDecision.AbandonAndPrompt)
    }

    @Test
    fun `会话重试达上限放弃并提示`() {
        // 红点：超上限仍排下一次重试，本断言红。
        val out = normal(SpeechResumeResolver.resolve(
            request(chunks(3, 4), block = 0, sentence = 1, reason = InterruptReason.NetworkError, sessionRetries = 5),
        ))
        assertTrue(out.retry is RetryDecision.AbandonAndPrompt)
        assertFalse(out.endOfBook)
    }

    @Test
    fun `同块失败达上限换下一块（高失败次数不再走退避档）`() {
        // 口径：同块连续失败达 SAME_BLOCK_FAILURE_LIMIT 即换下一块留痕；10 次失败已越过
        // 退避档，裁决为 SkipNextBlock，不再回 BackoffMs。退避基数翻倍 / 封顶在 backoffDelay
        // 内实现，退避档只覆盖阈值以下的失败次数。
        val out = normal(SpeechResumeResolver.resolve(
            request(chunks(3, 4), block = 0, sentence = 1, reason = InterruptReason.EngineError, blockFailures = 10),
        ))
        val skip = out.retry as RetryDecision.SkipNextBlock
        assertEquals(0, skip.fromBlock)
        assertEquals(1, skip.nextBlock)
    }

    // ---- 主路径：跳章 / 完成 / 指纹 ----

    @Test
    fun `跳章后旧断点作废落点当前块句首不回跳旧章`() {
        // 红点：跳章仍回旧章旧句，或旧断点未标作废，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 3), block = 1, sentence = 1, reason = InterruptReason.UserJumpChapter)))
        assertTrue(out.checkpointVoided)
        assertEquals(1, out.position.blockIndex)
        assertEquals(0, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
    }

    @Test
    fun `播放完成判书末无需动作`() {
        val out = normal(SpeechResumeResolver.resolve(request(chunks(3, 4), block = 1, sentence = 4, reason = InterruptReason.PlaybackCompleted)))
        assertTrue(out.endOfBook)
        assertTrue(out.retry is RetryDecision.NoAction)
        assertEquals(1, out.position.blockIndex)
        assertEquals(4, out.position.sentenceInBlock)
    }

    @Test
    fun `指纹不一致判位置失效并给最近可用块要求重建`() {
        // 红点：指纹失配仍照旧落点续播，或未标重建块，本断言红。
        val out = SpeechResumeResolver.resolve(request(chunks(3, 4), block = 0, sentence = 1, reason = InterruptReason.Pause, fingerprintMismatch = true))
        assertTrue(out is SpeechResumeOutcome.PositionInvalid)
        val invalid = out as SpeechResumeOutcome.PositionInvalid
        assertTrue(invalid.rebuildChunks)
        assertEquals(0, invalid.nearestBlock)
        assertEquals(1, invalid.nearestSentenceInBlock)
    }

    // ---- 边界：数据不足 / 不可受理 / 越界 ----

    @Test
    fun `空块列表判数据不足`() {
        val out = SpeechResumeResolver.resolve(request(emptyList(), block = 0, sentence = 0, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.DataInsufficient)
    }

    @Test
    fun `块号为负判不可受理`() {
        val out = SpeechResumeResolver.resolve(request(chunks(3), block = -1, sentence = 0, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.NotAdmissible)
    }

    @Test
    fun `句号为负判不可受理`() {
        val out = SpeechResumeResolver.resolve(request(chunks(3), block = 0, sentence = -2, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.NotAdmissible)
    }

    @Test
    fun `重试次数为负判不可受理`() {
        val out = SpeechResumeResolver.resolve(request(
            chunks(3), block = 0, sentence = 0, reason = InterruptReason.EngineError, sessionRetries = -1,
        ))
        assertTrue(out is SpeechResumeOutcome.NotAdmissible)
    }

    @Test
    fun `块号越界钳位到最近可用块判位置失效`() {
        val out = SpeechResumeResolver.resolve(request(chunks(3, 4), block = 9, sentence = 0, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.PositionInvalid)
        val invalid = out as SpeechResumeOutcome.PositionInvalid
        assertEquals(1, invalid.nearestBlock)
    }

    @Test
    fun `句号越界判位置失效`() {
        val out = SpeechResumeResolver.resolve(request(chunks(3, 4), block = 1, sentence = 9, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.PositionInvalid)
        val invalid = out as SpeechResumeOutcome.PositionInvalid
        assertEquals(1, invalid.nearestBlock)
    }

    @Test
    fun `当前为空块时前向找最近可用块`() {
        val out = SpeechResumeResolver.resolve(request(chunks(3, 0, 4), block = 1, sentence = 0, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.PositionInvalid)
        val invalid = out as SpeechResumeOutcome.PositionInvalid
        assertEquals(2, invalid.nearestBlock)
    }

    @Test
    fun `全部为空块判数据不足`() {
        val out = SpeechResumeResolver.resolve(request(chunks(0, 0), block = 0, sentence = 0, reason = InterruptReason.Pause))
        assertTrue(out is SpeechResumeOutcome.DataInsufficient)
    }

    @Test
    fun `单块书正常续播`() {
        val out = normal(SpeechResumeResolver.resolve(request(chunks(5), block = 0, sentence = 2, reason = InterruptReason.Pause)))
        assertEquals(0, out.position.blockIndex)
        assertEquals(2, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
    }

    @Test
    fun `单块书首句失败无上一块钳句首`() {
        // 红点：无上一块时仍记回退 1 句指向负下标，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(chunks(5), block = 0, sentence = 0, reason = InterruptReason.EngineError)))
        assertEquals(0, out.position.blockIndex)
        assertEquals(0, out.position.sentenceInBlock)
        assertEquals(0, out.position.backtrackSentences)
    }

    @Test
    fun `多原因并存按错误优先裁决`() {
        // 红点：同时带暂停与引擎错误时按暂停不回退，本断言红。
        val out = normal(SpeechResumeResolver.resolve(request(
            chunks(3, 4), block = 1, sentence = 2, reason = InterruptReason.Pause,
            secondary = setOf(InterruptReason.EngineError),
        )))
        assertEquals(1, out.position.backtrackSentences)
        assertEquals(1, out.position.sentenceInBlock)
    }

    @Test
    fun `跳章到已读章仍落当前章句首`() {
        val out = normal(resolve(
            request(chunks(3, 3, chapter = 1), block = 1, sentence = 2, reason = InterruptReason.UserJumpChapter),
        ))
        assertTrue(out.checkpointVoided)
        assertEquals(1, out.position.blockIndex)
        assertEquals(0, out.position.sentenceInBlock)
    }

    @Test
    fun `同输入两次裁决逐字段一致`() {
        val req = request(chunks(3, 4), block = 1, sentence = 2, reason = InterruptReason.EngineError, blockFailures = 2)
        val first = normal(SpeechResumeResolver.resolve(req))
        val second = normal(SpeechResumeResolver.resolve(req))
        assertEquals(first.position, second.position)
        assertEquals(first.retry, second.retry)
        assertEquals(first.endOfBook, second.endOfBook)
    }
}
