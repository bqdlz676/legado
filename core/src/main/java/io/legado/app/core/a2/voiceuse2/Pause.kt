package io.legado.app.core.a2.voiceuse2

/** 停顿类型：句末 / 句中逗顿 / 冒号 / 无标点。 */
enum class MarkKind { PERIOD, COMMA, COLON, NONE }

/**
 * 一次停顿插入结果。
 *
 * @param ms 停顿毫秒数；负输入收口到 0 并标 [clamped]
 * @param kind 命中的标点类型
 * @param clamped true＝基准停顿为负，已收口到 0
 */
data class PauseResult(val ms: Long, val kind: MarkKind, val clamped: Boolean)

/**
 * 停顿插入：按标点与句长插停顿。
 *
 * 为什么停顿先按标点分档再叠句长增量：句末停得比逗顿久是朗读直觉；句长只做小幅增量，
 * 长句末尾多喘一口气，但增量封顶，避免超长句把停顿拖成空档。负停顿在时间轴上不存在，
 * 收口到 0 并标 clamped，不向引擎传负值。
 */
object Pause {

    /** 句长增量封顶（字）：超过不再加停顿，防长句停顿失控。 */
    const val MAX_LENGTH_BONUS_CHARS = 30

    /** 每个计入句长增量的字折算毫秒数。 */
    const val LENGTH_BONUS_PER_CHAR_MS = 1L

    fun after(mark: Char, sentenceLength: Int, baseMs: Long): PauseResult {
        val kind = kindOf(mark)
        val length = sentenceLength.coerceAtLeast(0)
            .coerceAtMost(MAX_LENGTH_BONUS_CHARS)
        var ms = (baseMs * factor(kind)).toLong() + length * LENGTH_BONUS_PER_CHAR_MS
        var clamped = false
        if (ms < 0L) {
            ms = 0L
            clamped = true
        }
        return PauseResult(ms, kind, clamped)
    }

    private fun kindOf(mark: Char): MarkKind = when (mark) {
        '。', '！', '？' -> MarkKind.PERIOD
        '，', '、', '；' -> MarkKind.COMMA
        '：' -> MarkKind.COLON
        else -> MarkKind.NONE
    }

    private fun factor(kind: MarkKind): Double = when (kind) {
        MarkKind.PERIOD -> 1.0
        MarkKind.COMMA -> 0.5
        MarkKind.COLON -> 0.3
        MarkKind.NONE -> 0.15
    }
}
