package io.legado.app.core.voice

/**
 * 朗读断句排队纯 JVM 内核（W193；core 侧只出切块决策，不接 TTS 引擎、不起线程、不引平台 API）。
 *
 * 〔分工划界〕给定一章正文与一个续读起始下标，把正文切成供 TTS 逐块朗读的排队单元：
 * 按标点优先级收口、每块字数上限内二次切分、超长句按次级标点 → 字数硬切兜底；
 * 只产出块边界（原文下标区间）、块序号、是否句首、是否部分块与原句偏移。
 * 实际语音合成、语速、停顿时长、高亮与控制条归后置接线层，本件不出音频、不出坐标、不读皮肤。
 *
 * 〔断句优先级〕句末标点（。！？…；）＞ 逗号类（，、,）＞ 空白 ＞ 字数硬切；
 * 优先级只决定「同一候选位置取哪一级边界」，不改变原文顺序，块文本按原文逐字切片，
 * 全部块按序拼接必须与原文逐字相等。
 *
 * 〔边界口径〕空正文 / 全空白 → [SpeechChunkResult.NoBody]；起始下标越界 →
 * [SpeechChunkResult.OffsetOutOfRange]（钳位留痕）；切块数超阈值 → [SpeechChunkResult.TooManyChunks]；
 * 字数上限 ≤ 0 → [SpeechChunkResult.InvalidLimit]。禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔确定性〕纯函数：同输入两次结果逐字段一致；不读时区、不读 Locale、不读外部配置。
 */
object SpeechChunkPlanner {

    /** 默认每块字数上限：TTS 单块一口气朗读的经验长度；规格切片未给字数，此值为本件兜底口径。 */
    const val DEFAULT_MAX_CHARS: Int = 120

    /** 切块数超量拒绝阈值：超过此块数不静默照算，直接落 [SpeechChunkResult.TooManyChunks]。 */
    const val MAX_CHUNKS: Int = 5_000

    /** 句末标点：语气完足，断句优先级最高。 */
    private val SENTENCE_ENDERS: Set<Char> = setOf('。', '！', '？', '…', '；')

    /** 逗号类停顿标点：句中次级停顿，优先级次于句末。 */
    private val COMMA_PAUSES: Set<Char> = setOf('，', '、', ',')

    /**
     * 排队入口：对一章正文出朗读块序列；可从某字符下标续读。
     *
     * 校验顺序：无正文闸 → 上限非法闸 → 下标越界闸 → 切块 → 超量闸。
     * 任一非法维度落封闭 sealed 分支，禁默认值降级。
     *
     * @param text 章节正文；空串 / 纯空白返回 [SpeechChunkResult.NoBody]。
     * @param startOffset 续读起始字符下标（0 起，含）；越界返回 [SpeechChunkResult.OffsetOutOfRange]。
     * @param maxChars 每块字数上限；≤ 0 返回 [SpeechChunkResult.InvalidLimit]。
     * @return sealed 五分支：[SpeechChunkResult.Ready] / [SpeechChunkResult.NoBody] /
     *   [SpeechChunkResult.OffsetOutOfRange] / [SpeechChunkResult.TooManyChunks] /
     *   [SpeechChunkResult.InvalidLimit]。
     */
    fun plan(
        text: String,
        startOffset: Int = 0,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): SpeechChunkResult {
        // 无正文闸：连字符都没有，信号整体缺失，不补默认切块。
        if (text.isEmpty() || text.isBlank()) {
            return SpeechChunkResult.NoBody("正文为空或全空白：无字符可切，须上层回传章节正文")
        }
        // 上限非法闸：≤ 0 会让每块一条都留不下，属配置非法，不按默认值静默收口。
        if (maxChars <= 0) {
            return SpeechChunkResult.InvalidLimit(
                reason = "每块字数上限非法：$maxChars（须 > 0）",
                maxChars = maxChars,
            )
        }
        // 下标越界闸：越界不猜落点，钳位到合法区间并带回原请求值留痕，本态不出切块。
        if (startOffset < 0 || startOffset > text.length) {
            val clamped = startOffset.coerceIn(0, text.length)
            return SpeechChunkResult.OffsetOutOfRange(
                reason = "起始下标 $startOffset 越界（正文长度 ${text.length}），已钳位到 $clamped 留痕",
                requestedOffset = startOffset,
                clampedOffset = clamped,
            )
        }

        // 剩余正文闸：起点落在文末或纯空白尾部时没有可朗读字符，不产出空 Ready 冒充就绪。
        if (text.substring(startOffset).isBlank()) {
            return SpeechChunkResult.NoBody("续读起点 $startOffset 之后无剩余正文：须上层回传下一章")
        }

        // 续读首块定位：向前回溯到上一个句末标点之后，得到原句句首，算出截头偏移。
        val sentenceStart = previousSentenceStart(text, startOffset)
        val firstPartial = startOffset > sentenceStart
        val firstSentenceOffset = if (firstPartial) startOffset - sentenceStart else 0

        val chunks = buildChunks(text, startOffset, maxChars, firstPartial, firstSentenceOffset)

        // 超量闸：块数超阈值不静默截断照算，带回实际块数交上层分段排队。
        if (chunks.size > MAX_CHUNKS) {
            return SpeechChunkResult.TooManyChunks(
                reason = "切块 ${chunks.size} 个超出阈值 $MAX_CHUNKS，拒绝静默照算，交上层分段排队",
                chunkCount = chunks.size,
            )
        }
        return SpeechChunkResult.Ready(chunks = chunks, startOffset = startOffset)
    }

    // ---- 内部实现 ----

    /** 上一个句末标点之后的位置；前面没有句末标点则句首为 0。 */
    private fun previousSentenceStart(text: String, offset: Int): Int {
        var at = offset - 1
        while (at >= 0) {
            if (text[at] in SENTENCE_ENDERS) return at + 1
            at -= 1
        }
        return 0
    }

    /** 贪心切块：句末主动收口，逗号 / 空白为超上限兜底，仍超上限按字数硬切；硬切避让代理对。 */
    private fun buildChunks(
        text: String,
        from: Int,
        maxChars: Int,
        firstPartial: Boolean,
        firstSentenceOffset: Int,
    ): List<SpeechChunk> {
        val chunks = mutableListOf<SpeechChunk>()
        var cursor = from
        var seq = 0
        var partial = firstPartial
        var sentenceOffset = firstSentenceOffset
        var startsSentence = !firstPartial

        while (cursor < text.length) {
            val limit = minOf(cursor + maxChars, text.length)
            var sentenceCut = -1
            var commaCut = -1
            var spaceCut = -1
            var i = cursor
            while (i < limit) {
                val ch = text[i]
                when {
                    ch in SENTENCE_ENDERS -> {
                        sentenceCut = i + 1
                        break
                    }
                    ch in COMMA_PAUSES -> commaCut = i + 1
                    ch.isWhitespace() -> spaceCut = i + 1
                }
                i += 1
            }

            val cut: Int
            val boundary: ChunkBoundary
            val hardCut: Boolean
            when {
                sentenceCut > cursor -> {
                    cut = sentenceCut
                    boundary = ChunkBoundary.SENTENCE_END
                    hardCut = false
                }
                commaCut > cursor -> {
                    cut = commaCut
                    boundary = ChunkBoundary.COMMA_PAUSE
                    hardCut = false
                }
                spaceCut > cursor -> {
                    cut = spaceCut
                    boundary = ChunkBoundary.WHITESPACE
                    hardCut = false
                }
                else -> {
                    cut = safeHardCut(text, cursor, limit)
                    boundary = ChunkBoundary.HARD_CUT
                    hardCut = true
                }
            }

            chunks += SpeechChunk(
                seq = seq,
                sourceStart = cursor,
                sourceEndExclusive = cut,
                text = text.substring(cursor, cut),
                startsSentence = startsSentence,
                partial = partial,
                sentenceOffset = sentenceOffset,
                boundary = boundary,
                hardCut = hardCut,
            )

            cursor = cut
            seq += 1
            // 后续块不再是续读截头块；句首标记随上一块收口边界传递。
            startsSentence = boundary == ChunkBoundary.SENTENCE_END
            partial = false
            sentenceOffset = 0
        }
        return chunks
    }

    /**
     * 字数硬切安全位：切点落在代理对（高低代理）中间时右移一位到配对之后，
     * 不把一个码点切成两半；切点留痕由调用方置 [SpeechChunk.hardCut]，本函数只保字符安全。
     */
    private fun safeHardCut(text: String, cursor: Int, limit: Int): Int {
        var cut = limit
        if (cut > cursor && cut < text.length &&
            text[cut - 1].isHighSurrogate() && text[cut].isLowSurrogate()
        ) {
            cut += 1
        }
        return cut
    }
}

/**
 * 朗读块收口边界类型：句末 / 逗号类 / 空白 / 字数硬切。
 * 接线层可按边界类型分别取停顿档位；本件只标类型，不定时长。
 */
enum class ChunkBoundary { SENTENCE_END, COMMA_PAUSE, WHITESPACE, HARD_CUT }

/**
 * 单个朗读排队块（不可变；下标对齐原文，[sourceEndExclusive] 为排他上界）。
 *
 * @param seq 块序号：本次返回序列内 0 起递增，不回跳。
 * @param sourceStart 块在正文中的起始下标（含）。
 * @param sourceEndExclusive 块在正文中的结束下标（排他）。
 * @param text 块文本原文逐字切片，未做 trim、未补省略号。
 * @param startsSentence 本块是否起句：上一块以句末标点收口，或续读起点落在句首。
 * @param partial 本块是否续读部分块：仅续读首块可能为 true，原句被截头。
 * @param sentenceOffset 部分块在原句内的字符偏移；非部分块为 0。
 * @param boundary 收口边界类型。
 * @param hardCut 是否字数硬切留痕：true 表示本块无标点边界，由容量兜底切开。
 */
data class SpeechChunk(
    val seq: Int,
    val sourceStart: Int,
    val sourceEndExclusive: Int,
    val text: String,
    val startsSentence: Boolean,
    val partial: Boolean,
    val sentenceOffset: Int,
    val boundary: ChunkBoundary,
    val hardCut: Boolean,
)

/**
 * 朗读断句排队封闭结果：就绪 / 无正文 / 下标越界 / 超量拒绝 / 上限非法 五态互斥，禁 `null`。
 *
 * TTS 引擎选择、播放控制与高亮样式不在本件，归后置接线层。
 */
sealed class SpeechChunkResult {

    /** 就绪：切块序列已产出；[chunks] 按原文顺序，序号单调递增，区间首尾相接。 */
    data class Ready(
        val chunks: List<SpeechChunk>,
        val startOffset: Int,
    ) : SpeechChunkResult()

    /** 无正文：空串 / 全空白；[reason] 非空带处置方向，不拿空集合冒充「无数据」。 */
    data class NoBody(val reason: String) : SpeechChunkResult()

    /** 下标越界：[requestedOffset] 越界，[clampedOffset] 为钳位后下标留痕；本态不出切块。 */
    data class OffsetOutOfRange(
        val reason: String,
        val requestedOffset: Int,
        val clampedOffset: Int,
    ) : SpeechChunkResult()

    /** 超量拒绝：切块数超阈值；[chunkCount] 带回实际块数，交上层分段排队，不在本件内静默截断。 */
    data class TooManyChunks(
        val reason: String,
        val chunkCount: Int,
    ) : SpeechChunkResult()

    /** 上限非法：每块字数上限 ≤ 0；[maxChars] 带回非法入参留痕，不按默认值静默收口。 */
    data class InvalidLimit(
        val reason: String,
        val maxChars: Int,
    ) : SpeechChunkResult()
}
