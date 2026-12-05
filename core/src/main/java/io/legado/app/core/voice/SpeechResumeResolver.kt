package io.legado.app.core.voice

import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 朗读断点续播定位与失败重试裁决纯 JVM 内核（core 侧只出位置与重试决策，不接 TTS 引擎、
 * 不起线程、不读时钟 / 网络 / 文件、不引平台与 UI 类型；纯函数，同输入两次结果逐字段一致）。
 *
 * 〔本件定位〕给定块列表 + 当前块号 + 块内句号 + 中断原因 + 重试计数，裁决续播落点（块号 +
 * 块内首句号 + 回退句数）、重试档（立即 / 退避毫秒 / 换下一块 / 放弃提示 / 无需动作）、是否
 * 书末、是否重建块、sealed 四态。语音合成、高亮、控制条、持久化归后置接线层。
 *
 * 〔相邻域分工〕[SpeechChunkPlanner] 切块边界；本件只算断点落点与重试档。
 * `core/schedule/RetryBackoff` 只管通用退避算术；本件裁决档位，退避毫秒按本件常量表折算。
 * `core/session/ReadingSessionSnapshot` 只管快照编解码；本件不序列化、不存盘。
 *
 * 〔中断处置〕暂停 / 切后台：原落点续播不重读，回退 0 句。引擎 / 网络错误：回退一句重读，
 * 用户已手动回退则不二次回退。同块连续失败 [SAME_BLOCK_FAILURE_LIMIT] 次换下一块留痕；
 * 会话重试达上限放弃提示。跳章：旧断点作废，不回跳旧章。播放完成：判书末不再给下一块。
 * 指纹不一致：判位置失效，给最近可用块并要求重建块。
 *
 * 〔边界口径〕空列表 / 无可用块 → [SpeechResumeOutcome.DataInsufficient]；负值入参 →
 * [SpeechResumeOutcome.NotAdmissible]；越界 / 空块 → [SpeechResumeOutcome.PositionInvalid]
 * （带最近可用块留痕）。禁 `null`、禁抛异常、禁静默降级。
 */
object SpeechResumeResolver {

    /** 同一块连续失败上限：派单规则明文 3 次换下一块并留痕。 */
    const val SAME_BLOCK_FAILURE_LIMIT: Int = 3

    /** 会话级重试上限：兜底——规格未给会话重试次数；累计 5 次仍失败则放弃提示，防空烧。 */
    const val MAX_SESSION_RETRIES: Int = 5

    /** 首次退避基数（毫秒）：兜底——规格只给词间停顿未给失败退避；500ms 取立刻重试与久等之间。 */
    const val BACKOFF_BASE_MS: Long = 500L

    /** 退避指数因子：兜底取值，逐次翻倍。 */
    const val BACKOFF_FACTOR: Double = 2.0

    /** 退避上限（毫秒）：兜底，防止退避时间极大时挂出超长等待。 */
    const val BACKOFF_MAX_MS: Long = 8_000L

    /** 裁决入口：空列表闸 → 负值闸 → 多原因合并 → 指纹失效闸 → 完成闸 → 越界闸 → 按原因分流。 */
    fun resolve(request: SpeechResumeRequest): SpeechResumeOutcome {
        // 空列表闸：连块都没有，信号整体缺失，不补默认首块。
        if (request.chunks.isEmpty()) {
            return SpeechResumeOutcome.DataInsufficient(
                reason = "朗读块列表为空：无块可定位，须上层先重建块列表",
            )
        }
        // 非法负值闸：块号 / 句号 / 重试计数为负属入参非法，不钳位照算。
        if (request.currentBlock < 0 || request.currentSentenceInBlock < 0 ||
            request.sessionRetryCount < 0 || request.blockFailures < 0
        ) {
            return SpeechResumeOutcome.NotAdmissible(
                reason = "入参存在负值：块号=${request.currentBlock}，" +
                    "块内句号=${request.currentSentenceInBlock}，" +
                    "会话重试=${request.sessionRetryCount}，同块失败=${request.blockFailures}",
            )
        }

        val reason = mergeReason(request.reason, request.secondaryReasons)
        val usable = usableBlocks(request.chunks)

        // 无可用块闸：块列表全是空块（句子数 0），不产出空落点冒充就绪。
        if (usable.isEmpty()) {
            return SpeechResumeOutcome.DataInsufficient(
                reason = "块列表中无句子数 > 0 的可用块：须上层重建块列表",
            )
        }

        // 指纹失效闸：文本有改动导致旧块失效，判位置失效并给最近可用块，要求重建块。
        if (request.fingerprintMismatch) {
            val nearest = nearestUsable(request.chunks, usable, request.currentBlock, request.currentSentenceInBlock)
            return SpeechResumeOutcome.PositionInvalid(
                reason = "块列表与文本指纹不一致：旧断点位置失效，已给最近可用块",
                nearestBlock = nearest.first,
                nearestSentenceInBlock = nearest.second,
                rebuildChunks = true,
            )
        }

        // 播放完成闸：判书末，落点收在最后一个可用块末尾，不再给下一块。
        if (reason == InterruptReason.PlaybackCompleted) {
            val last = usable.last()
            return SpeechResumeOutcome.Normal(
                position = ResumePosition(
                    blockIndex = last.blockIndex,
                    sentenceInBlock = last.sentenceCount,
                    backtrackSentences = 0,
                ),
                retry = RetryDecision.NoAction,
                endOfBook = true,
                rebuildChunks = false,
                checkpointVoided = false,
            )
        }

        // 落点越界闸：块号超出列表，钳到最近可用块留痕，不猜落点。
        if (request.currentBlock >= request.chunks.size) {
            val nearest = nearestUsable(request.chunks, usable, request.currentBlock, request.currentSentenceInBlock)
            return SpeechResumeOutcome.PositionInvalid(
                reason = "块号 ${request.currentBlock} 越界（共 ${request.chunks.size} 块），已钳位到最近可用块",
                nearestBlock = nearest.first,
                nearestSentenceInBlock = nearest.second,
                rebuildChunks = false,
            )
        }

        val current = request.chunks[request.currentBlock]

        // 空块 / 句号越界闸：当前块句子数 0 或句号越界，按最近可用块收口。
        if (current.sentenceCount <= 0 ||
            request.currentSentenceInBlock > current.sentenceCount
        ) {
            val nearest = nearestUsable(request.chunks, usable, request.currentBlock, request.currentSentenceInBlock)
            return SpeechResumeOutcome.PositionInvalid(
                reason = "当前块 ${request.currentBlock} 句子数=${current.sentenceCount}，" +
                    "句号=${request.currentSentenceInBlock} 越界，已钳位到最近可用块",
                nearestBlock = nearest.first,
                nearestSentenceInBlock = nearest.second,
                rebuildChunks = false,
            )
        }

        return when (reason) {
            InterruptReason.Pause, InterruptReason.Background ->
                resolveLifecycle(request, current, usable)

            InterruptReason.EngineError, InterruptReason.NetworkError ->
                resolveError(request, current, usable)

            InterruptReason.UserJumpChapter ->
                resolveJump(current)

            InterruptReason.PlaybackCompleted ->
                // 已在上方完成闸收口；枚举六支穷尽，此分支不可达。
                resolveLifecycle(request, current, usable)
        }

    }

    // ---- 内部实现 ----

    /** 生命周期中断（暂停 / 切后台）：原落点续播，不重读已完成句子，回退 0 句。 */
    private fun resolveLifecycle(
        request: SpeechResumeRequest,
        current: SpeechChunkInfo,
        usable: List<SpeechChunkInfo>,
    ): SpeechResumeOutcome {
        // 块已读完（句号 == 句子数）：推进到下一个可用块句首；无下一块则判书末。
        val finishedBlock = request.currentSentenceInBlock >= current.sentenceCount
        val next = if (finishedBlock) nextUsable(usable, current.blockIndex) else null
        val endOfBook = finishedBlock && next == null

        val position = when {
            next != null -> ResumePosition(next.blockIndex, 0, 0)
            else -> ResumePosition(current.blockIndex, request.currentSentenceInBlock, 0)
        }

        return SpeechResumeOutcome.Normal(
            position = position,
            retry = RetryDecision.Immediate,
            endOfBook = endOfBook,
            rebuildChunks = false,
            checkpointVoided = false,
        )
    }

    /** 错误中断（引擎 / 网络）：回退一句重读；会话重试上限闸放弃，同块失败上限闸换块，退避档由会话重试计数驱动。 */
    private fun resolveError(
        request: SpeechResumeRequest,
        current: SpeechChunkInfo,
        usable: List<SpeechChunkInfo>,
    ): SpeechResumeOutcome {
        // 会话级上限闸：累计重试仍失败，放弃并提示，不再排下一次尝试。
        if (request.sessionRetryCount >= MAX_SESSION_RETRIES) {
            return SpeechResumeOutcome.Normal(
                position = ResumePosition(current.blockIndex, request.currentSentenceInBlock, 0),
                retry = RetryDecision.AbandonAndPrompt,
                endOfBook = false,
                rebuildChunks = false,
                checkpointVoided = false,
            )
        }

        // 同块连续失败上限闸：换下一块并留痕；无下一块则判书末并放弃提示。
        if (request.blockFailures >= SAME_BLOCK_FAILURE_LIMIT) {
            val next = nextUsable(usable, current.blockIndex)
            if (next == null) {
                return SpeechResumeOutcome.Normal(
                    position = ResumePosition(current.blockIndex, current.sentenceCount, 0),
                    retry = RetryDecision.AbandonAndPrompt,
                    endOfBook = true,
                    rebuildChunks = false,
                    checkpointVoided = false,
                )
            }
            return SpeechResumeOutcome.Normal(
                position = ResumePosition(next.blockIndex, 0, 0),
                retry = RetryDecision.SkipNextBlock(
                    fromBlock = current.blockIndex,
                    nextBlock = next.blockIndex,
                    trace = "块 ${current.blockIndex} 连续失败 ${request.blockFailures} 次，换下一块 ${next.blockIndex}",
                ),
                endOfBook = false,
                rebuildChunks = false,
                checkpointVoided = false,
            )
        }

        // 回退一句：用户已手动回退过则不再二次回退，避免重复读同一句。
        val backtrack = if (request.manualBacktracked) 0 else 1
        val position = backtrackOneSentence(usable, current, request.currentSentenceInBlock, backtrack)

        // 退避档位由会话重试计数驱动，同块失败次数只驱动上方换块闸；两计数分立，互不混用。
        val retryAttempt = request.sessionRetryCount
        val retry = when {
            retryAttempt <= 1 -> RetryDecision.Immediate
            else -> RetryDecision.BackoffMs(backoffDelay(retryAttempt))
        }

        return SpeechResumeOutcome.Normal(
            position = position,
            retry = retry,
            endOfBook = false,
            rebuildChunks = false,
            checkpointVoided = false,
        )
    }

    /** 跳章中断：旧断点作废，落点以跳章后当前块句首为准；本件不回算、不回跳到旧章。 */
    private fun resolveJump(current: SpeechChunkInfo): SpeechResumeOutcome {
        return SpeechResumeOutcome.Normal(
            position = ResumePosition(current.blockIndex, 0, 0),
            retry = RetryDecision.Immediate,
            endOfBook = false,
            rebuildChunks = false,
            checkpointVoided = true,
        )
    }

    /** 回退一句：块内首句则退回上一个可用块的末句；无上一块则钳在句首，回退句数记 0 留痕。 */
    private fun backtrackOneSentence(
        usable: List<SpeechChunkInfo>,
        current: SpeechChunkInfo,
        sentenceInBlock: Int,
        backtrack: Int,
    ): ResumePosition {
        if (backtrack == 0) {
            return ResumePosition(current.blockIndex, sentenceInBlock, 0)
        }
        if (sentenceInBlock > 0) {
            return ResumePosition(current.blockIndex, sentenceInBlock - 1, 1)
        }
        val prev = prevUsable(usable, current.blockIndex)
            ?: return ResumePosition(current.blockIndex, 0, 0)
        return ResumePosition(prev.blockIndex, prev.sentenceCount - 1, 1)
    }

    /** 退避毫秒：基数 × 因子^(次数-1)，封顶 [BACKOFF_MAX_MS]；次数 ≤1 由调用方走立即档。internal 供单测直测封顶算术。 */
    internal fun backoffDelay(failures: Int): Long {
        val attempt = (failures - 1).coerceAtLeast(0)
        val raw = BACKOFF_BASE_MS * BACKOFF_FACTOR.pow(attempt.toDouble())
        return raw.roundToLong().coerceAtMost(BACKOFF_MAX_MS).coerceAtLeast(0L)
    }

    /** 可用块：句子数 > 0；空块不进续播落点候选。 */
    private fun usableBlocks(chunks: List<SpeechChunkInfo>): List<SpeechChunkInfo> =
        chunks.filter { it.sentenceCount > 0 }

    /** 下一个可用块；无则 null。 */
    private fun nextUsable(usable: List<SpeechChunkInfo>, blockIndex: Int): SpeechChunkInfo? =
        usable.firstOrNull { it.blockIndex > blockIndex }

    /** 上一个可用块；无则 null。 */
    private fun prevUsable(usable: List<SpeechChunkInfo>, blockIndex: Int): SpeechChunkInfo? =
        usable.lastOrNull { it.blockIndex < blockIndex }

    /** 最近可用块：块号先钳位到列表区间，空块向前找再向后找；句号钳到块内合法区间。 */
    private fun nearestUsable(
        chunks: List<SpeechChunkInfo>,
        usable: List<SpeechChunkInfo>,
        requestedBlock: Int,
        requestedSentence: Int,
    ): Pair<Int, Int> {
        val clampedBlock = requestedBlock.coerceIn(0, chunks.size - 1)
        val anchor = chunks[clampedBlock]
        val target = when {
            anchor.sentenceCount > 0 -> anchor
            else -> nextUsable(usable, anchor.blockIndex) ?: prevUsable(usable, anchor.blockIndex) ?: usable.first()
        }
        val sentence = requestedSentence.coerceIn(0, (target.sentenceCount - 1).coerceAtLeast(0))
        return target.blockIndex to sentence
    }

    /** 多原因合并优先级：错误 > 跳章 > 完成 > 后台 > 暂停；同批原因取最高档裁决。 */
    private fun mergeReason(
        primary: InterruptReason,
        secondary: Set<InterruptReason>,
    ): InterruptReason {
        val ordered = listOf(
            InterruptReason.EngineError,
            InterruptReason.NetworkError,
            InterruptReason.UserJumpChapter,
            InterruptReason.PlaybackCompleted,
            InterruptReason.Background,
            InterruptReason.Pause,
        )
        val all = setOf(primary) + secondary
        return ordered.first { it in all }
    }
}

/**
 * 朗读块定位信息（不可变；块序号对齐块列表下标）。
 *
 * @param blockIndex 块序号：0 起，与块列表下标一致。
 * @param firstSentence 块首句在全书句子序列中的序号（0 起）；供上层高亮对齐，本件落点用块内句号。
 * @param sentenceCount 块内句子数；0 视为空块，不进续播落点候选。
 * @param chapterIndex 所属章序号；跳章裁决按章归属隔离，本件不回算旧章。
 */
data class SpeechChunkInfo(
    val blockIndex: Int,
    val firstSentence: Int,
    val sentenceCount: Int,
    val chapterIndex: Int,
)

/**
 * 续播裁决入参（不可变；时间戳与耗时由调用方注入，本件不读时钟）。
 *
 * @param chunks 朗读块列表；空列表落 [SpeechResumeOutcome.DataInsufficient]。
 * @param currentBlock 当前块号（0 起）。
 * @param currentSentenceInBlock 当前块内已读句号（0 起；== 句子数表示块已读完）。
 * @param reason 主中断原因。
 * @param manualBacktracked 用户是否已手动回退过；true 时错误中断不再二次回退。
 * @param sessionRetryCount 本次会话累计重试次数；达 [SpeechResumeResolver.MAX_SESSION_RETRIES] 放弃提示。
 * @param blockFailures 同一块连续失败次数；达 [SpeechResumeResolver.SAME_BLOCK_FAILURE_LIMIT] 换下一块。
 * @param fingerprintMismatch 块列表与文本指纹是否不一致；true 判位置失效并要求重建块。
 * @param secondaryReasons 同时附带的其他中断原因；按优先级合并裁决。
 */
data class SpeechResumeRequest(
    val chunks: List<SpeechChunkInfo>,
    val currentBlock: Int,
    val currentSentenceInBlock: Int,
    val reason: InterruptReason,
    val manualBacktracked: Boolean,
    val sessionRetryCount: Int,
    val blockFailures: Int = 0,
    val fingerprintMismatch: Boolean = false,
    val secondaryReasons: Set<InterruptReason> = emptySet(),
)

/**
 * 续播落点（不可变）。
 *
 * @param blockIndex 续播块号。
 * @param sentenceInBlock 续播块内首句号（0 起）。
 * @param backtrackSentences 需回退句数；0 表示不重读已完成句子。
 */
data class ResumePosition(
    val blockIndex: Int,
    val sentenceInBlock: Int,
    val backtrackSentences: Int,
)

/** 中断原因封闭枚举：暂停 / 切后台 / 引擎错误 / 网络错误 / 用户跳章 / 播放完成。 */
enum class InterruptReason {
    /** 用户手动暂停：原落点续播。 */
    Pause,

    /** App 切后台后回前台：原落点续播，不重读已完成句子。 */
    Background,

    /** TTS 引擎错误：回退一句重读，按失败次数走重试档。 */
    EngineError,

    /** 网络错误（在线语音源）：回退一句重读，按失败次数走重试档。 */
    NetworkError,

    /** 用户手动跳到别章：旧断点作废，不回跳旧章。 */
    UserJumpChapter,

    /** 播放完成：判书末，不再给下一块。 */
    PlaybackCompleted,
}

/** 重试决策封闭四档 + 无需动作：立即 / 退避毫秒 / 换下一块 / 放弃并提示 / 无需动作。 */
sealed class RetryDecision {

    /** 立即重试：不等待，从回退后落点继续。 */
    object Immediate : RetryDecision()

    /** 退避后重试：[delayMs] 为等待毫秒，已封顶。 */
    data class BackoffMs(val delayMs: Long) : RetryDecision()

    /** 换下一块：[fromBlock] 连续失败留痕，落点走 [nextBlock] 句首。 */
    data class SkipNextBlock(
        val fromBlock: Int,
        val nextBlock: Int,
        val trace: String,
    ) : RetryDecision()

    /** 放弃并提示：会话重试达上限或无下一块，交接线层提示用户。 */
    object AbandonAndPrompt : RetryDecision()

    /** 无需动作：播放完成等终态，不排下一次尝试。 */
    object NoAction : RetryDecision()
}

/**
 * 续播裁决封闭结论四态：正常 / 位置失效 / 数据不足 / 不可受理，互斥禁 `null`。
 * 落点与重试档位只在 [Normal] 内给出；失效态带最近可用块留痕。
 */
sealed class SpeechResumeOutcome {

    /** 正常裁决：落点、重试档、书末标记、是否重建块、旧断点是否作废齐备。 */
    data class Normal(
        val position: ResumePosition,
        val retry: RetryDecision,
        val endOfBook: Boolean,
        val rebuildChunks: Boolean,
        val checkpointVoided: Boolean,
    ) : SpeechResumeOutcome()

    /** 位置失效：落点越界 / 空块 / 指纹不一致；[nearestBlock] + [nearestSentenceInBlock] 为最近可用落点。 */
    data class PositionInvalid(
        val reason: String,
        val nearestBlock: Int,
        val nearestSentenceInBlock: Int,
        val rebuildChunks: Boolean,
    ) : SpeechResumeOutcome()

    /** 数据不足：块列表为空或无可用块；须上层先重建块列表。 */
    data class DataInsufficient(val reason: String) : SpeechResumeOutcome()

    /** 不可受理：入参负值等非法维度；不钳位照算，交上层修正入参。 */
    data class NotAdmissible(val reason: String) : SpeechResumeOutcome()
}
