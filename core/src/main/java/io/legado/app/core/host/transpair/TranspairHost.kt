package io.legado.app.core.host.transpair

/**
 * 句对对齐宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 对齐口径：
 * - 切句：按句读标点（中英文句号、问号、叹号、分号与换行）切分，句尾标点随句保留；
 *   空白句与纯标点段丢弃。
 * - 配对：两侧句子按下标一一配对；配不上的原文句进未配对原文清单，配不上的译文句
 *   进未配对译文清单。
 * - 两侧句数一致且非空进 Ready；句数不等进 Degraded；两侧均无句子进 Empty；
 *   时间戳为负直接进 Failed 态，清单归零位，不做兜底猜测。
 */
class TranspairHost {

    private val recorder = TranspairStatsRecorder()

    private var initialized = false
    private var last: PairOutcome = emptyOutcome()

    /** 投递一个对齐事件，返回迁移回执。 */
    fun accept(event: PairEvent): PairOutcome = when (event) {
        is PairEvent.Align -> align(event.source, event.target, event.nowMs)
        is PairEvent.Reset -> onReset()
    }

    /**
     * 按原文句串与译文句串切句并配对；非法时间戳返回 INVALID 回执，清单归零。
     */
    fun align(source: String, target: String, nowMs: Long): PairOutcome {
        recorder.recordAlign()
        if (nowMs < 0) {
            recorder.recordInvalid()
            initialized = true
            last = PairOutcome(emptyReport(), PairMark.INVALID, "nowMs negative")
            return last
        }
        val sourceSentences = splitSentences(source)
        val targetSentences = splitSentences(target)
        if (sourceSentences.isEmpty() && targetSentences.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = PairOutcome(emptyReport(), PairMark.EMPTY, "")
            return last
        }
        val pairCount = minOf(sourceSentences.size, targetSentences.size)
        val pairs = ArrayList<SentencePair>(pairCount)
        for (i in 0 until pairCount) {
            pairs.add(
                SentencePair(
                    sourceIndex = i,
                    targetIndex = i,
                    source = sourceSentences[i],
                    target = targetSentences[i],
                ),
            )
            recorder.recordPaired()
        }
        val unpairedSource = sourceSentences.drop(pairCount)
        val unpairedTarget = targetSentences.drop(pairCount)
        val report = PairReport(
            pairs = pairs,
            unpairedSource = unpairedSource,
            unpairedTarget = unpairedTarget,
            sourceCount = sourceSentences.size,
            targetCount = targetSentences.size,
            pairedCount = pairCount,
        )
        val unequal = sourceSentences.size != targetSentences.size
        if (unequal) {
            recorder.recordUnequal()
            recorder.recordDegraded()
        } else {
            recorder.recordReady()
        }
        val mark = if (unequal) PairMark.UNEQUAL else PairMark.OK
        initialized = true
        last = PairOutcome(report = report, mark = mark, reason = "")
        return last
    }

    /** 当前对齐只读回执。 */
    fun state(): PairOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): PairStage = when {
        !initialized -> PairStage.Empty
        last.mark == PairMark.INVALID -> PairStage.Failed
        last.mark == PairMark.EMPTY -> PairStage.Empty
        last.mark == PairMark.UNEQUAL -> PairStage.Degraded
        else -> PairStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TranspairStats = recorder.snapshot()

    private fun onReset(): PairOutcome {
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun splitSentences(text: String): List<String> {
        val sentences = ArrayList<String>()
        val current = StringBuilder()
        for (ch in text) {
            current.append(ch)
            if (ch in DELIMITERS) {
                val sentence = current.toString().trim()
                if (hasContent(sentence)) sentences.add(sentence)
                current.setLength(0)
            }
        }
        val tail = current.toString().trim()
        if (hasContent(tail)) sentences.add(tail)
        return sentences
    }

    /** 纯标点 / 空白段丢弃：段内不含任何句读标点之外的有效字符。 */
    private fun hasContent(segment: String): Boolean {
        if (segment.isEmpty()) return false
        return segment.any { it !in DELIMITERS && !it.isWhitespace() }
    }

    private fun emptyReport(): PairReport = PairReport(
        pairs = emptyList(),
        unpairedSource = emptyList(),
        unpairedTarget = emptyList(),
        sourceCount = 0,
        targetCount = 0,
        pairedCount = 0,
    )

    private fun emptyOutcome(): PairOutcome = PairOutcome(
        report = emptyReport(),
        mark = PairMark.OK,
        reason = "",
    )

    private companion object {

        /** 句读标点集合：中英句号、问号、叹号、分号与换行。 */
        val DELIMITERS: Set<Char> = setOf('。', '！', '？', '；', '!', '?', ';', '.', '\n')
    }
}
