package io.legado.app.core.text.layout.wordcount

/**
 * 全书字数统计只读快照：章数、三套总数、各类标记次数、被折算小注数、排除字数、章均正文。
 *
 * 〔记账口径〕分散在章累加与小注折算两处的计数集中收口，对外只暴露不可变快照，
 * 调试回执不得就地改计数；各口径逐项对齐 [WordCountStats] 内的私有累计值。
 */
data class WordCountStats(
    val chapterCount: Int,
    val rawCount: Int,
    val bodyCount: Int,
    val weighted: Int,
    val emptyCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val skippedCount: Int,
    val convertedNoteCount: Int,
    val excludedCount: Int,
    val averageBodyPerChapter: Int,
)

/**
 * 统计累计器：边汇总边记账，最后出 [WordCountStats] 快照。
 *
 * 〔章均口径〕平均每章正文 = bodyCount / 成功计入章数；无计入章时为 0，不除零。
 */
class WordCountStatsCollector {

    private var _chapterCount = 0
    private var _raw = 0
    private var _body = 0
    private var _weighted = 0
    private var _empty = 0
    private var _assumed = 0
    private var _clamped = 0
    private var _skipped = 0
    private var _convertedNotes = 0
    private var _excluded = 0

    /** 记一章正文；[skipped] 为真表示该章是坏数据被跳过，不进三套总数。 */
    fun recordChapter(result: CountResult, skipped: Boolean = false) {
        if (skipped) {
            _skipped += 1
            return
        }
        _chapterCount += 1
        _raw += result.rawCount
        _body += result.bodyCount
        _weighted += result.weighted
        _assumed += result.assumedCount
        if (result.empty) _empty += 1
    }

    /** 记一条小注折算结果；[converted] 为真表示该注按双行半字折算过。 */
    fun recordNote(result: NoteResult, converted: Boolean) {
        if (result.clamped) _clamped += 1
        if (converted) _convertedNotes += 1
    }

    /** 累加被开关排除的小注 / 标题字数；只留痕，不进三套总数。 */
    fun addExcluded(count: Int) {
        _excluded += count
    }

    /** 出只读快照；章均正文按成功计入章数整除，无章时为 0。 */
    fun snapshot(): WordCountStats =
        WordCountStats(
            chapterCount = _chapterCount,
            rawCount = _raw,
            bodyCount = _body,
            weighted = _weighted,
            emptyCount = _empty,
            assumedCount = _assumed,
            clampedCount = _clamped,
            skippedCount = _skipped,
            convertedNoteCount = _convertedNotes,
            excludedCount = _excluded,
            averageBodyPerChapter = if (_chapterCount == 0) 0 else _body / _chapterCount,
        )
}
