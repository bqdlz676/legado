package io.legado.app.core.text.layout.wordcount

/**
 * 汇总开关：是否把小注、标题计入正文与阅读量口径。
 *
 * 〔留痕口径〕未开的小注 / 标题不计入总数，但字数进 [SumResult.excludedCount] 留痕，
 * 不静默丢弃，便于总字数与正文对账。
 */
data class SumSpec(
    val countNotes: Boolean = false,
    val countTitles: Boolean = false,
)

/**
 * 一章待汇总条目：正文三套数 + 小注字数（已按 [Note] 折算）+ 标题字数。
 *
 * @property noteCount 该章小注折算后字数；开关关闭时进 excludedCount。
 * @property titleCount 该章标题字数；开关关闭时进 excludedCount。
 */
data class ChapterEntry(
    val body: CountResult,
    val noteCount: Int = 0,
    val titleCount: Int = 0,
)

/**
 * 全书字数汇总结果；只读快照，不归并回改。
 *
 * @property rawCount 各章正文 rawCount 合计。
 * @property bodyCount 各章正文 bodyCount 合计，加上已计入的小注 / 标题字数。
 * @property weighted 各章正文 weighted 合计，加上已计入的小注 / 标题字数。
 * @property excludedCount 被开关排除的小注与标题字数合计（留痕，不进三套总数）。
 * @property chapterCount 成功计入汇总的章数；被跳过的坏章不计入。
 * @property skipped 三套数出现负值而跳过的坏章数。
 * @property empty 章列表为空时标真，三套数与留痕均 0。
 * @property assumedCount 各章 assumed（落 OTHER 字符）累计。
 * @property includedNotes 已计入的小注字数合计；未开开关时为 0。
 * @property includedTitles 已计入的标题字数合计；未开开关时为 0。
 */
data class SumResult(
    val rawCount: Int,
    val bodyCount: Int,
    val weighted: Int,
    val excludedCount: Int,
    val chapterCount: Int,
    val skipped: Int,
    val empty: Boolean,
    val assumedCount: Int,
    val includedNotes: Int,
    val includedTitles: Int,
)

/**
 * 章级累加器：按章累加三套数，坏章跳过不污染总数；排除项进 excludedCount 留痕。
 */
object Sum {

    /** 汇总章列表；空表标 [SumResult.empty]；三套数任一为负的章整章跳过标 skipped。 */
    fun sum(chapters: List<ChapterEntry>, spec: SumSpec): SumResult {
        if (chapters.isEmpty()) {
            return SumResult(
                rawCount = 0,
                bodyCount = 0,
                weighted = 0,
                excludedCount = 0,
                chapterCount = 0,
                skipped = 0,
                empty = true,
                assumedCount = 0,
                includedNotes = 0,
                includedTitles = 0,
            )
        }

        var raw = 0
        var body = 0
        var weighted = 0
        var excluded = 0
        var skipped = 0
        var assumed = 0
        var includedNotes = 0
        var includedTitles = 0
        var counted = 0

        for (chapter in chapters) {
            val b = chapter.body
            val badChapter = b.rawCount < 0 || b.bodyCount < 0 || b.weighted < 0 ||
                chapter.noteCount < 0 || chapter.titleCount < 0
            if (badChapter) {
                skipped += 1
                continue
            }

            counted += 1
            raw += b.rawCount
            body += b.bodyCount
            weighted += b.weighted
            assumed += b.assumedCount

            if (spec.countNotes) {
                body += chapter.noteCount
                weighted += chapter.noteCount
                includedNotes += chapter.noteCount
            } else {
                excluded += chapter.noteCount
            }

            if (spec.countTitles) {
                body += chapter.titleCount
                weighted += chapter.titleCount
                includedTitles += chapter.titleCount
            } else {
                excluded += chapter.titleCount
            }
        }

        return SumResult(
            rawCount = raw,
            bodyCount = body,
            weighted = weighted,
            excludedCount = excluded,
            chapterCount = counted,
            skipped = skipped,
            empty = false,
            assumedCount = assumed,
            includedNotes = includedNotes,
            includedTitles = includedTitles,
        )
    }
}
