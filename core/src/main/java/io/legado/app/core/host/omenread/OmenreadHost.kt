package io.legado.app.core.host.omenread

/**
 * 异象识别状态机迁移器（纯 JVM，可单测）。
 *
 * 识别要点（对应派单主题：异象识别）：
 * - 按内置征兆词表在段落中扫所有连续子串命中，记偏移、类别与可信度分；
 * - 重叠命中按「先起、词长优先」贪心保留，被舍弃的计入 overlapDroppedCount 并落 Degraded；
 * - 可信度 = 基础分 + 上下文加成（后接见 / 出 / 现），夹紧 0–100；空段落或零命中落 Empty；
 * - 词表缺失落 Failed。
 */
class OmenreadHost {

    /** 当前识别快照（不可变，外部只读）。 */
    var state: ReadState = ReadState(emptyList(), 0, 0, 0L)
        private set

    /** 宿主显式状态。 */
    var stage: ReadStage = ReadStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadMark = ReadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OmenreadStats = OmenreadStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: OmenreadEvent): ReadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is OmenreadEvent.Analyze -> onAnalyze(event.text, event.nowMs)
            is OmenreadEvent.LexiconMissing -> onLexiconMissing(event.reason)
            OmenreadEvent.Reset -> onReset()
        }
        return state
    }

    private fun onAnalyze(text: String, nowMs: Long) {
        if (text.isEmpty()) {
            state = ReadState(emptyList(), 0, 0, nowMs)
            stage = ReadStage.Empty
            reason = "段落为空"
            lastMark = ReadMark.PLAIN
            return
        }
        val raw = mutableListOf<RawHit>()
        LEXICON.forEach { word ->
            occurrences(text, word.lemma).forEach { offset ->
                raw.add(
                    RawHit(
                        word = word,
                        start = offset,
                        end = offset + word.lemma.length,
                    ),
                )
            }
        }
        val kept = mutableListOf<OmenHit>()
        var dropped = 0
        val ordered = raw.sortedWith(compareBy({ it.start }, { -(it.end - it.start) }))
        ordered.forEach { candidate ->
            val overlap = kept.any { hit -> candidate.start < hit.endOffset && candidate.end > hit.startOffset }
            if (overlap) {
                dropped += 1
            } else {
                kept.add(
                    OmenHit(
                        lemma = candidate.word.lemma,
                        category = candidate.word.category,
                        startOffset = candidate.start,
                        endOffset = candidate.end,
                        confidence = confidenceOf(candidate.word, text, candidate.end),
                    ),
                )
            }
        }
        val scored = kept.count { it.confidence >= SCORE_PASS }
        state = ReadState(kept, kept.size, scored, nowMs)
        stats = stats.copy(overlapDroppedCount = stats.overlapDroppedCount + dropped)
        stats = stats.copy(hitCount = stats.hitCount + kept.size)
        reason = ""
        when {
            kept.isEmpty() -> {
                stage = ReadStage.Empty
                lastMark = ReadMark.PLAIN
            }
            dropped > 0 -> {
                stage = ReadStage.Degraded
                lastMark = ReadMark.DEGRADED
            }
            else -> {
                stage = ReadStage.Ready
                lastMark = ReadMark.PLAIN
            }
        }
    }

    private fun onLexiconMissing(reason: String) {
        state = ReadState(emptyList(), 0, 0, 0L)
        stage = ReadStage.Failed
        this.reason = reason
        lastMark = ReadMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        state = ReadState(emptyList(), 0, 0, 0L)
        stage = ReadStage.Empty
        reason = ""
        lastMark = ReadMark.PLAIN
    }

    private fun occurrences(text: String, lemma: String): List<Int> {
        val out = mutableListOf<Int>()
        var from = 0
        while (true) {
            val idx = text.indexOf(lemma, from)
            if (idx < 0) {
                break
            }
            out.add(idx)
            from = idx + 1
        }
        return out
    }

    private fun confidenceOf(word: OmenWord, text: String, afterOffset: Int): Int {
        val bonus = if (afterOffset < text.length && text[afterOffset] in CONTEXT_CHARS) CONTEXT_BONUS else 0
        return clampInt(word.baseScore + bonus, SCORE_MIN, SCORE_MAX)
    }

    private fun clampInt(value: Int, min: Int, max: Int): Int =
        when {
            value < min -> min
            value > max -> max
            else -> value
        }

    private data class RawHit(val word: OmenWord, val start: Int, val end: Int)

    companion object {
        /** 可信度及格线：达到即计入 scoredCount。 */
        const val SCORE_PASS: Int = 60

        /** 可信度下界（含）。 */
        const val SCORE_MIN: Int = 0

        /** 可信度上界（含）。 */
        const val SCORE_MAX: Int = 100

        /** 上下文加成：命中后接这些字符时可信度上浮。 */
        private const val CONTEXT_BONUS: Int = 5

        /** 上下文触发字符（见 / 出 / 现）。 */
        private val CONTEXT_CHARS: Set<Char> = setOf('见', '出', '现')

        /** 内置征兆词表：词、类别、基础可信度分。 */
        val LEXICON: List<OmenWord> = listOf(
            OmenWord("彗星", "彗孛", 90),
            OmenWord("星孛", "孛彗", 82),
            OmenWord("流星", "陨星", 70),
            OmenWord("日食", "日蚀", 95),
            OmenWord("月食", "月蚀", 95),
            OmenWord("白虹", "虹蜺", 60),
            OmenWord("妖星", "妖星", 80),
            OmenWord("星陨", "星陨", 85),
            OmenWord("云气", "云气", 50),
            OmenWord("太白昼见", "太白", 88),
        )
    }
}
