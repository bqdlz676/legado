package io.legado.app.model.localBook

import io.legado.app.core.compute.ChapterSplitContract
import io.legado.app.data.entities.BookChapter
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.StringUtils
import java.nio.charset.Charset

/**
 * `ChapterSplitContract.decide` 决策回注桥（app 接线层，纯 JVM，不读时钟 / 不碰 IO）。
 *
 * 分工（不另起一套合并 / 切分规则）：
 *  - 残章并入谁、超长章在哪几个段落边界切开、哪些条目无法决断，全部由 core
 *    [ChapterSplitContract] 纯内核出封闭决策；本桥只把决策真改到章表上——并入的残章
 *    从目录摘除并把字节区间折进目标章，超长章按段落边界复刻成多段，无法决断的条目标
 *    可见留痕、保留整章待人工处置，不猜默认落点、不在句中硬切。
 *  - 主备关系：本桥只消费内核决策结果；内核落 [ChapterSplitContract.ChapterDecision.Unresolvable]
 *    时原样保留章节并挂标记，不把它解释成「已保留 / 已合并 / 已切分」。
 *  - 尺子不变：并入 / 切分后的 `start` / `end` 仍按目标编码前缀把字符偏移折算成字节偏移，
 *    与老路径 `BookChapter.start/end` 同一把尺子；既有按偏移切片取正文的读取链路不改尺子。
 *
 * 〔适用口径〕决策回注目前只接本地 TXT 引擎分章路径（正文文本、段首偏移、字符区间齐备）；
 * 结构化目录（EPUB / UMD / PDF / Mobi）的条目来自原生书签 / 目录，正文边界不是字符偏移，
 * 不走本桥并入 / 切分，只保留原生目录与既有阅读分段。
 */
object ChapterDecisionApplier {

    /**
     * 回注输入条目：章表条目 + 内核判定所需的正文统计。
     *
     * @property chapter 既有章表条目（名 / 字节偏移 / 卷层级 / 字数 / url）。
     * @property bodyLength 正文字符数（不含标题）；与内核 `ChapterEntry.bodyLength` 同口径。
     * @property level 目录层级；0 = 卷内章，≥1 = 卷 / 部 / 篇骨架标题（与内核 `HEADING_LEVEL_MIN` 对齐）。
     * @property paragraphOffsets 章内段落边界字符偏移（0 起始段首下标，升序）；切分切点只落这些边界。
     * @property bodyStartChar 本章正文在全书中的字符起始偏移（含标题行之后）；缺省为 0。
     * @property bodyEndChar 本章正文在全书中的字符终止偏移；缺省为 0。
     */
    data class DecisionEntry(
        val chapter: BookChapter,
        val bodyLength: Int,
        val level: Int,
        val paragraphOffsets: List<Int>,
        val bodyStartChar: Int = 0,
        val bodyEndChar: Int = 0,
    )

    /**
     * 一回决策回注的回执：各态计数 + 可回源条目清单。
     *
     * @property kept 保留为独立章的条目数。
     * @property merged 并入相邻章而从目录摘除的残章数。
     * @property split 被超长切分拆出的章数（原章 + 复刻段合计按段计）。
     * @property unresolved 无法决断、保留整章挂待人工标记的条目数。
     * @property mergedInto 被并入残章标题清单（并入谁见目标章变量 `mergedFrom`）。
     * @property splitTitles 切分出的各段标题清单。
     * @property unresolved 无法决断条目标题与理由清单。
     * @property notes 回注过程留痕（边界缺失 / 切点去重 / 无正文文本回落整章等）。
     */
    data class DecisionReport(
        val kept: Int,
        val merged: Int,
        val split: Int,
        val unresolvedCount: Int,
        val mergedInto: List<String>,
        val splitTitles: List<String>,
        val unresolved: List<String>,
        val notes: List<String>,
    )

    /** 切分段序号中文序数：段数超过三时回退阿拉伯数字，不虚构第四档。 */
    private val SEGMENT_ORDINALS = listOf("上", "中", "下", "四", "五", "六", "七", "八", "九", "十")

    /**
     * 跑内核决策并把四态回注到章表。
     *
     * @param entries 章表条目 + 正文统计；顺序即目录顺序。
     * @param text 全书解码文本；`SplitAt` 需要按字符偏移切字节边界，缺省时超长章保留整章并留痕。
     * @param charset 文件编码；字符偏移 → 字节偏移按此前缀编码折算。
     * @return `(回注后章表, 回执)`；并入摘除、超长复刻、无法决断标记全部落回后的章表上。
     */
    fun apply(
        entries: List<DecisionEntry>,
        text: String?,
        charset: Charset?,
    ): Pair<ArrayList<BookChapter>, DecisionReport> {
        if (entries.isEmpty()) {
            return ArrayList<BookChapter>() to DecisionReport(
                kept = 0, merged = 0, split = 0, unresolvedCount = 0,
                mergedInto = emptyList(), splitTitles = emptyList(),
                unresolved = emptyList(), notes = listOf("目录为空，无决策条目"),
            )
        }

        val kernelEntries = entries.map { entry ->
            ChapterSplitContract.ChapterEntry(
                title = entry.chapter.title,
                bodyLength = entry.bodyLength,
                level = entry.level,
                paragraphOffsets = entry.paragraphOffsets,
            )
        }
        val decisions = ChapterSplitContract.decide(kernelEntries)

        val output = ArrayList<BookChapter>()
        val surviving = HashMap<Int, BookChapter>()
        val mergedInto = mutableListOf<String>()
        val splitTitles = mutableListOf<String>()
        val unresolved = mutableListOf<String>()
        val notes = mutableListOf<String>()
        var kept = 0
        var merged = 0
        var split = 0
        var unresolvedCount = 0

        decisions.forEachIndexed { index, decision ->
            val entry = entries[index]
            val chapter = entry.chapter
            when (decision) {
                is ChapterSplitContract.ChapterDecision.Keep -> {
                    output += chapter
                    surviving[index] = chapter
                    kept += 1
                }

                is ChapterSplitContract.ChapterDecision.MergeInto -> {
                    val target = surviving[decision.targetIndex]
                        ?: entries.getOrNull(decision.targetIndex)?.chapter
                    if (target == null) {
                        // 目标章已不在存活表（链上已被摘）：不猜并入对象，保留残章并记无法决断留痕。
                        chapter.tag = composeTag(chapter.tag, "并入目标缺失，保留待人工合并")
                        output += chapter
                        surviving[index] = chapter
                        unresolvedCount += 1
                        unresolved += "${chapter.title}：${decision.reason}"
                        notes += "第 $index 章并入目标 ${decision.targetIndex} 不可达，未摘除"
                        return@forEachIndexed
                    }
                    foldIntoTarget(target, chapter, decision.side)
                    target.putVariable("mergedFrom", chapter.title)
                    target.tag = composeTag(target.tag, "已并入残章「${chapter.title}」")
                    merged += 1
                    mergedInto += chapter.title
                    notes += "第 $index 章「${chapter.title}」${mergeSideLabel(decision.side)} 并入第 ${decision.targetIndex} 章：${decision.reason}"
                }

                is ChapterSplitContract.ChapterDecision.SplitAt -> {
                    val segments = splitChapter(entry, decision.offsets, text, charset, splitTitles, notes)
                    if (segments.isEmpty()) {
                        // 无正文文本 / 无边界可落：保留整章，不句中硬切，挂待人工留痕。
                        chapter.tag = composeTag(chapter.tag, "超长章缺段落文本，保留整章待人工分段")
                        output += chapter
                        surviving[index] = chapter
                        unresolvedCount += 1
                        unresolved += "${chapter.title}：${decision.reason}"
                        return@forEachIndexed
                    }
                    output += segments
                    surviving[index] = segments.first()
                    split += segments.size
                    notes += "第 $index 章「${chapter.title}」${decision.reason}"
                }

                is ChapterSplitContract.ChapterDecision.Unresolvable -> {
                    chapter.tag = composeTag(chapter.tag, "目录待人工分段：${decision.reason}")
                    output += chapter
                    surviving[index] = chapter
                    unresolvedCount += 1
                    unresolved += "${chapter.title}：${decision.reason}"
                }
            }
        }

        val report = DecisionReport(
            kept = kept,
            merged = merged,
            split = split,
            unresolvedCount = unresolvedCount,
            mergedInto = mergedInto,
            splitTitles = splitTitles,
            unresolved = unresolved,
            notes = notes,
        )
        return output to report
    }

    /** 残章区间折进目标章：前并入扩目标尾界，后并入扩目标首界；不丢字节段。 */
    private fun foldIntoTarget(
        target: BookChapter,
        source: BookChapter,
        side: ChapterSplitContract.MergeSide,
    ) {
        val sourceStart = source.start
        val sourceEnd = source.end
        when (side) {
            ChapterSplitContract.MergeSide.Predecessor -> {
                if (sourceEnd != null) {
                    target.end = maxOf(target.end ?: sourceEnd, sourceEnd)
                }
            }
            ChapterSplitContract.MergeSide.Successor -> {
                if (sourceStart != null) {
                    target.start = minOf(target.start ?: sourceStart, sourceStart)
                }
            }
        }
    }

    /**
     * 超长章按段落边界复刻成多段；首段保留原 url，后续段按「书名 + 序 + 段标题」重出 url。
     * 切点字符偏移经编码前缀折算成字节偏移；无正文文本时返回空表，由调用方保留整章。
     */
    private fun splitChapter(
        entry: DecisionEntry,
        offsets: List<Int>,
        text: String?,
        charset: Charset?,
        splitTitles: MutableList<String>,
        notes: MutableList<String>,
    ): List<BookChapter> {
        val chapter = entry.chapter
        if (text == null || charset == null || entry.bodyEndChar <= entry.bodyStartChar) {
            return emptyList()
        }
        val bodyStart = entry.bodyStartChar.coerceIn(0, text.length)
        val bodyEnd = entry.bodyEndChar.coerceIn(bodyStart, text.length)
        val boundaries = listOf(bodyStart) +
                offsets.map { (bodyStart + it).coerceIn(bodyStart, bodyEnd) } +
                listOf(bodyEnd)
        val distinct = boundaries.distinct().sorted()
        if (distinct.size <= 2) {
            notes += "章「${chapter.title}」切点去重后仅剩首尾边界，未复刻分段"
            return emptyList()
        }

        val segments = ArrayList<BookChapter>()
        for (k in 1 until distinct.size) {
            val segStartChar = distinct[k - 1]
            val segEndChar = distinct[k]
            val ordinal = SEGMENT_ORDINALS.getOrElse(k - 1) { k.toString() }
            val segTitle = "${chapter.title}·$ordinal"
            val segment = chapter.copy(
                title = segTitle,
                index = chapter.index,
                start = charOffsetToBytes(text, segStartChar, charset),
                end = charOffsetToBytes(text, segEndChar, charset),
            )
            if (k > 1) {
                segment.url = MD5Utils.md5Encode16("${chapter.url}#seg$k")
            }
            segment.wordCount = StringUtils.wordCountFormat((segEndChar - segStartChar))
            segments += segment
            splitTitles += segTitle
        }
        return segments
    }

    /** 字符偏移 → 字节偏移：前缀按目标编码重新编码取长度，边界落在字符 / 字节边界上。 */
    private fun charOffsetToBytes(text: String, offset: Int, charset: Charset): Long {
        val clamped = offset.coerceIn(0, text.length)
        return text.substring(0, clamped).toByteArray(charset).size.toLong()
    }

    /** 附加标记拼接：既有 tag 保留，多标记以顿号分隔，不覆盖内核 / 引擎已留痕。 */
    private fun composeTag(existing: String?, addition: String): String {
        if (existing.isNullOrBlank()) return addition
        if (addition in existing) return existing
        return "$existing、$addition"
    }

    private fun mergeSideLabel(side: ChapterSplitContract.MergeSide): String =
        when (side) {
            ChapterSplitContract.MergeSide.Predecessor -> "并入前一章"
            ChapterSplitContract.MergeSide.Successor -> "并入后一章"
        }
}
