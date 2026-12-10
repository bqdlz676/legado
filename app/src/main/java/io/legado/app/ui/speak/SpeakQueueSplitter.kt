package io.legado.app.ui.speak

/**
 * 朗读队列分句与停顿插入纯函数内核：按句末标点切句、超长句二次切分、段间插停顿、
 * 切点不跨句，收成 [SpeakQueueState] 出口（纯 JVM，零平台 / 视图 / 配置依赖）。
 *
 * 为什么存在：把「正文怎么排成朗读队列」这套封闭规则抽成无状态纯函数：同一
 * `(正文, 单句上限, 停顿时长)` 两次调用结论逐字段一致；不联网、不读时钟、不读 Prefs、
 * 不持有可变状态，可在单测里逐分支推演。校验未过显式拒绝（带原因），不抛异常、
 * 不出空集合冒充就绪。
 *
 * 〔切分口径〕
 * - 一级切分：句末标点（全角 。！？…； 与半角 .!?;）处收口，标点随前句保留；
 * - 二级切分：句长超上限时先在逗号类停顿标点（全角 ，、 与半角 ,:）处收口，
 *   仍超容量再按字数硬切，硬切避让代理对，不把一个码点切成两半；
 * - 停顿插入：相邻两句之间夹一条 PAUSE 条目，末尾句后不留停顿；
 * - 切点不跨句：任何朗读条目都不跨句末边界，句与句不在同一条目内合并。
 *
 * 〔边界口径〕空串 / 纯空白 → [SpeakRejectReason.EMPTY_TEXT]；可见字符全为标点 →
 * [SpeakRejectReason.ONLY_PUNCTUATION]；停顿毫秒为负 → [SpeakRejectReason.NEGATIVE_PAUSE]；
 * 上限 ≤ 0 → [SpeakRejectReason.INVALID_LIMIT]；二次切分后仍有条目超引擎硬顶 →
 * [SpeakRejectReason.SENTENCE_OVER_ENGINE_LIMIT]。禁 `null` 兜底、禁静默降级、禁空白态。
 */
object SpeakQueueSplitter {

    /** 句末标点：语气完足，一级收口边界。全角与半角同表收录。 */
    private val SENTENCE_ENDERS: Set<String> = setOf(
        "。", "！", "？", "…", "；",
        ".", "!", "?", ";",
    )

    /** 逗号类停顿标点：句中次级停顿，二级切分的首选边界。全角与半角同表收录。 */
    private val COMMA_PAUSES: Set<String> = setOf(
        "，", "、", ",", ":",
    )

    /** 判定「纯标点」所用的可见标点集合：句末表 ∪ 逗号表。 */
    private val PUNCTUATION: Set<String> = SENTENCE_ENDERS + COMMA_PAUSES

    /**
     * 发起一轮分句排队：先校验四组非法维度，再一级切句、二级兜底、容量闸门，最后编排停顿。
     *
     * @param text 待朗读正文段落；空串 / 纯空白返回 [SpeakQueueState.Rejected]。
     * @param maxSentenceChars 单句（单块）字数上限；≤ 0 返回 [SpeakRejectReason.INVALID_LIMIT]。
     * @param pauseMillis 段间停顿时长（毫秒）；< 0 返回 [SpeakRejectReason.NEGATIVE_PAUSE]。
     * @return sealed 出口：[SpeakQueueState.Queued] / [SpeakQueueState.Rejected]；
     *   初始态 [SpeakQueueState.Idle] 不由本入口产出。
     */
    fun split(
        text: String,
        maxSentenceChars: Int = SpeakQueueLimits.DEFAULT_MAX_SENTENCE_CHARS,
        pauseMillis: Int = SpeakQueueLimits.DEFAULT_PAUSE_MILLIS,
    ): SpeakQueueState {
        // 空正文闸：连字符都没有，信号整体缺失，不补默认句串。
        if (text.isEmpty() || text.isBlank()) {
            return SpeakQueueState.Rejected(
                reason = SpeakRejectReason.EMPTY_TEXT,
                message = "正文为空或全空白：无字符可切，须上层回传段落正文",
            )
        }
        // 纯标点闸：可见字符全是标点 / 空白，没有可朗读正文，本件不凭空补句读。
        if (text.all { it.isWhitespace() || it.toString() in PUNCTUATION }) {
            return SpeakQueueState.Rejected(
                reason = SpeakRejectReason.ONLY_PUNCTUATION,
                message = "字符全为标点 / 空白：没有可朗读的正文，须上层回传含正文的段落",
            )
        }
        // 停顿负值闸：停顿不能为负时长，不按 0 静默收口。
        if (pauseMillis < 0) {
            return SpeakQueueState.Rejected(
                reason = SpeakRejectReason.NEGATIVE_PAUSE,
                message = "段间停顿时长为负：$pauseMillis 毫秒（须 ≥ 0）",
            )
        }
        // 上限非法闸：≤ 0 会让每块一条都留不下，属配置非法。
        if (maxSentenceChars <= 0) {
            return SpeakQueueState.Rejected(
                reason = SpeakRejectReason.INVALID_LIMIT,
                message = "单句字数上限非法：$maxSentenceChars（须 > 0）",
            )
        }

        val rawSentences = splitAtEnders(text)
        val chunks: MutableList<String> = mutableListOf<String>()
        for (sentence in rawSentences) {
            // 逗号类停顿只在句长超上限时作二级收口；未超上限的短句整体保留，不在逗号处断开。
            val clauses = if (sentence.length > maxSentenceChars) {
                splitAtCommas(sentence)
            } else {
                listOf(sentence)
            }
            clauses.forEach { clause ->
                chunks += capacityCut(clause, maxSentenceChars)
            }
        }

        // 引擎硬顶闸：二次切分后仍有条目超硬顶，拒载交上层分段排队，不在本件内再硬切。
        val over = chunks.firstOrNull { it.length > SpeakQueueLimits.ENGINE_MAX_CHARS }
        if (over != null) {
            return SpeakQueueState.Rejected(
                reason = SpeakRejectReason.SENTENCE_OVER_ENGINE_LIMIT,
                message = "切分后条目 ${over.length} 字超引擎硬顶 " +
                    "${SpeakQueueLimits.ENGINE_MAX_CHARS}，拒载交上层分段排队",
            )
        }

        val entries = interleavePauses(chunks, pauseMillis)
        return SpeakQueueState.Queued(
            entries = entries,
            sentenceCount = chunks.size,
            pauseCount = (chunks.size - 1).coerceAtLeast(0),
        )
    }

    /** 以事件形式发起排队：等价于 [split]，供上层按事件归约持有状态。 */
    fun split(event: SpeakQueueEvent.Enqueue): SpeakQueueState =
        split(event.text, event.maxSentenceChars, event.pauseMillis)

    // ---- 内部实现 ----

    /** 一级切句：扫到句末标点即收口一句，标点随前句；空 / 空白切片丢弃。 */
    private fun splitAtEnders(text: String): List<String> {
        val sentences: MutableList<String> = mutableListOf<String>()
        var start = 0
        text.forEachIndexed { index, ch ->
            if (ch.toString() in SENTENCE_ENDERS) {
                val slice = text.substring(start, index + 1)
                if (slice.isNotBlank()) sentences += slice
                start = index + 1
            }
        }
        val tail = text.substring(start)
        if (tail.isNotBlank()) sentences += tail
        return sentences
    }

    /** 二级首选边界：句长超限时在逗号类停顿标点处收口，标点随前子句。 */
    private fun splitAtCommas(sentence: String): List<String> {
        val clauses: MutableList<String> = mutableListOf<String>()
        var start = 0
        sentence.forEachIndexed { index, ch ->
            if (ch.toString() in COMMA_PAUSES) {
                val slice = sentence.substring(start, index + 1)
                if (slice.isNotBlank()) clauses += slice
                start = index + 1
            }
        }
        val tail = sentence.substring(start)
        if (tail.isNotBlank()) clauses += tail
        return clauses
    }

    /** 容量硬切：按上限切段；切点落在代理对中间时右移一位，不切半个码点。 */
    private fun capacityCut(clause: String, limit: Int): List<String> {
        if (clause.length <= limit) return listOf<String>(clause)
        val out: MutableList<String> = mutableListOf<String>()
        var cursor = 0
        while (cursor < clause.length) {
            var end = minOf(cursor + limit, clause.length)
            if (end > cursor && end < clause.length &&
                clause[end - 1].isHighSurrogate() && clause[end].isLowSurrogate()
            ) {
                end += 1
            }
            out += clause.substring(cursor, end)
            cursor = end
        }
        return out
    }

    /** 停顿编排：句条目之间夹一条 PAUSE 条目，末尾不留停顿；序号 0 起单调递增。 */
    private fun interleavePauses(chunks: List<String>, pauseMillis: Int): List<SpeakQueueEntry> {
        val entries: MutableList<SpeakQueueEntry> = mutableListOf<SpeakQueueEntry>()
        var seq = 0
        chunks.forEachIndexed { index, chunk ->
            entries += SpeakQueueEntry(
                seq = seq,
                kind = SpeakEntryKind.SENTENCE,
                text = chunk,
                pauseMillis = 0,
            )
            seq += 1
            if (index < chunks.lastIndex) {
                entries += SpeakQueueEntry(
                    seq = seq,
                    kind = SpeakEntryKind.PAUSE,
                    text = "",
                    pauseMillis = pauseMillis,
                )
                seq += 1
            }
        }
        return entries
    }
}
