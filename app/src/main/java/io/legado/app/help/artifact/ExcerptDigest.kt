package io.legado.app.help.artifact

import kotlin.math.abs
import kotlin.math.min

/**
 * 摘录合集：多条读书摘录汇总成一份集子的纯 JVM 装配内核（A 段纯新增；无状态、无 IO、不联网）。
 *
 * ## 职责边界（与相邻既有契约的分工，防重复造轮子）
 *
 * - W67 [io.legado.app.core.compute.ExcerptCardLayout] 管单张分享卡的三段排版与档位缩放；
 *   本件不排版、不算格数、不出字号，只消费摘录纯数据。
 * - W80 [io.legado.app.core.annotate.AnnotationExport] 管批注 / 摘录的导出组织与 Markdown 渲染；
 *   本件不渲染 Markdown、不做分片、不写持久化，集子最终导出的文本格式另单承接。
 * - 本件唯一职责：**集子装配与去重**——完全重复去重（保留最早）、包含吞并（记被吞短条）、
 *   近似并列留痕（不强删，交人工取舍）、稳定排序、序号编号、超限截断留痕；边界一律落 sealed
 *   分支，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * ## 口径冻结
 *
 * - 章节序号 0 起始，与 W80 `AnnotationExport.ExportAnnotation.chapterIndex` 同口径；章标题空白兜底「第 N 章」。
 * - 完全重复键 = 归一后书名 + 章节序号 + 归一原文；同键保留 `sequence` 最小者（最早入卷）。
 * - 包含吞并仅限同书同章：归一短条是归一长条子串即并入；跨书不吞并，避免误并异文。
 * - 近似配对仅限同书同章：归一 Levenshtein 距离 ≤ 入口阈即成对，两条都保留，不自动择一。
 * - 排序：跨书书名字典序 → 同书章序 → 入卷次序兜底，结果确定可复现；超限按归一长度降序保留并记截断数。
 *
 * 纯 JVM：不 import `android.*` / `io.legado.app.ui.*`，普通 JVM 单测可直接构造快照断言。
 */
object ExcerptDigest {

    /** 成集条目数下限最小允许值：下限至少 1 条，0 / 负下限属规格越界。 */
    const val MIN_ENTRY_LIMIT: Int = 1

    /** 成集单条标记：原文独立条 / 吞并短条后的长条 / 近似并列；一条可兼带多个标记。 */
    enum class DigestFlag(
        /** 中文展示名，集子条目与留痕清单以此为准。 */
        val wire: String,
    ) {
        /** 未参与吞并、未配近似对的独立摘录条。 */
        ORIGINAL("原文"),

        /** 吞并了至少一条短条的长条；被吞短条见 [MergedStrip.swallowed]。 */
        EXTENDED("合并长条"),

        /** 与另一条同书同章近似并列；两条均保留，交人工取舍。 */
        APPROX_PAIR("近似并列"),
        ;
    }

    /**
     * 单条摘录快照（注入只读；本件不扫库表、不回查原文）。
     * @param bookTitle 书名；空白即不可回源，整条拒绝。
     * @param chapterIndex 章节序号（0 起始）；负值属位置越界，整条拒绝。
     * @param chapterTitle 章标题；空串时集子里按序号兜底渲染「第 N 章」。
     * @param text 摘录原文；归一后为空整条拒绝。
     * @param sequence 入卷次序（0 起始）；完全重复时保留次序最小者，即「最早」。
     */
    data class DigestExcerpt(
        val bookTitle: String,
        val chapterIndex: Int,
        val chapterTitle: String,
        val text: String,
        val sequence: Int,
    )

    /**
     * 包含吞并记录：长条及其吞并进来的全部短条；短条原值原样保留，不裁字、不摘批注。
     * @param longBookTitle 长条所属书名。
     * @param longChapterIndex 长条所属章节序号（0 起始）。
     * @param longChapterTitle 长条章标题；空串时与集子条目同口径兜底渲染。
     * @param longText 吞并后的长条原文（归一前原文，供回源核对）。
     * @param swallowed 被吞并的短条清单；空清单不产生本记录。
     */
    data class MergedStrip(
        val longBookTitle: String,
        val longChapterIndex: Int,
        val longChapterTitle: String,
        val longText: String,
        val swallowed: List<DigestExcerpt>,
    ) {
        /** 被吞并短条数；与 [swallowed] 同口径，供上层汇总留痕。 */
        val swallowedCount: Int get() = swallowed.size
    }

    /**
     * 近似并列对：同书同章、归一后编辑距离在阈内；两条都留在集子里，本件不自动择一。
     * @param bookTitle 两条共同书名。
     * @param chapterIndex 两条共同章节序号（0 起始）。
     * @param firstText 对中第一条原文。
     * @param secondText 对中第二条原文。
     * @param distance 归一后 Levenshtein 距离；≤ 入口给定阈。
     */
    data class ApproxPair(
        val bookTitle: String,
        val chapterIndex: Int,
        val firstText: String,
        val secondText: String,
        val distance: Int,
    )

    /**
     * 集子中的一条落定条目（不可变纯数据；序号 1 起始，排序后统一编号）。
     * @param no 条目序号（1 起始，集子内连续）。
     * @param bookTitle 书名。
     * @param chapterIndex 章节序号（0 起始）。
     * @param chapterName 章名展示串：标题优先，空标题兜底「第 N 章」。
     * @param text 条目原文（归一前原文）。
     * @param length 归一后字符数；排序与超限截断按此口径。
     * @param flags 来源标记清单；顺序固定为原文 / 合并长条 / 近似并列。
     */
    data class DigestEntry(
        val no: Int,
        val bookTitle: String,
        val chapterIndex: Int,
        val chapterName: String,
        val text: String,
        val length: Int,
        val flags: List<DigestFlag>,
    )

    /**
     * 摘录合集（不可变纯数据；四态结果的载荷）。
     * @param entries 落定条目，已按书名字典序 + 章序 + 入卷次序排定并连续编号。
     * @param exactDuplicatesRemoved 完全重复去重剔除数；不含包含吞并与超限截断。
     * @param approxPairs 近似并列对清单；条目标记 [DigestFlag.APPROX_PAIR]，两侧均保留。
     * @param truncatedCount 超上限截断剔除数；0 表示未发生截断。
     * @param totalInput 入口原始摘录条数；与条目 + 去重 + 吞并 + 截断对账用。
     */
    data class Digest(
        val entries: List<DigestEntry>,
        val exactDuplicatesRemoved: Int,
        val approxPairs: List<ApproxPair>,
        val truncatedCount: Int,
        val totalInput: Int,
    )

    /** 合集装配封闭结果：已成集 / 部分成集（有吞并或近似并列）/ 摘录为空 / 数据不足 四态互斥，禁 `null`。 */
    sealed class DigestOutcome {

        /**
         * 已成集：无包含吞并、无近似并列；[digest] 为落定集子，[dropped] 为超限截断剔除数。
         * 完全重复去重不计入 [dropped]，其条数见 [Digest.exactDuplicatesRemoved]。
         */
        data class Compiled(
            val digest: Digest,
            val dropped: Int,
        ) : DigestOutcome()

        /** 部分成集：发生过包含吞并，或存在近似并列对；[merged] 为吞并留痕清单，[reason] 一句中文说明成因与条数。 */
        data class PartiallyCompiled(
            val digest: Digest,
            val merged: List<MergedStrip>,
            val reason: String,
        ) : DigestOutcome()

        /** 摘录列表为空：没有任何快照可汇编；区别于「有快照但文本全空」。 */
        data class Empty(
            val reason: String,
        ) : DigestOutcome()

        /** 数据不足 / 规格非法：文本空、书名空、章序负、上下限越界、近似阈 ≤0、成集不足下限；待补数据后重试。 */
        data class InsufficientData(
            val reason: String,
        ) : DigestOutcome()
    }

    /**
     * 合集装配入口：校验规格 → 完全重复去重 → 包含吞并 → 近似配对 → 稳定排序 → 下限校验 → 超限截断。
     * 纯函数：不读时钟、不联网、不写文件系统、不就地改动入参列表；全部结果为内存结构体。
     * @param excerpts 摘录原始列表（顺序任意，入口内按次序与排序键重排）。
     * @param minEntries 成集条目数下限；< [MIN_ENTRY_LIMIT] 或 > [maxEntries] 属越界。
     * @param maxEntries 成集条目数上限；< [MIN_ENTRY_LIMIT] 属越界；超出按长度降序截断并记条数。
     * @param approxThreshold 近似编辑距离上限；≤ 0 属规格非法。
     */
    fun compile(
        excerpts: List<DigestExcerpt>,
        minEntries: Int,
        maxEntries: Int,
        approxThreshold: Int,
    ): DigestOutcome {
        // 1. 摘录为空：没有任何快照；区别于「有快照但文本全空」。
        if (excerpts.isEmpty()) {
            return DigestOutcome.Empty("摘录数为 0，无可汇编成集的摘录")
        }

        // 2. 书名空白：出处不可回源，整条拒绝；不用空串 / 书名号冒充来源。
        excerpts.firstOrNull { it.bookTitle.isBlank() }?.let {
            return DigestOutcome.InsufficientData(
                "第 ${it.sequence + 1} 条书名为空，书目身份缺失，拒绝汇编",
            )
        }

        // 3. 文本为空：归一后无有效字符；不造空文条目录入集子。
        excerpts.firstOrNull { normalize(it.text).isEmpty() }?.let {
            return DigestOutcome.InsufficientData(
                "第 ${it.sequence + 1} 条摘录文本为空白，无有效字符，拒绝汇编",
            )
        }

        // 4. 章序为负：位置口径非法，同 W80 非负序号口径。
        excerpts.firstOrNull { it.chapterIndex < 0 }?.let {
            return DigestOutcome.InsufficientData(
                "第 ${it.sequence + 1} 条章节序号为负（${it.chapterIndex}），位置口径非法",
            )
        }

        // 5. 上下限越界：下限 < 1、上限 < 1、下限 > 上限，三种均属规格非法。
        if (minEntries < MIN_ENTRY_LIMIT || maxEntries < MIN_ENTRY_LIMIT) {
            return DigestOutcome.InsufficientData(
                "条目下限 $minEntries / 上限 $maxEntries 存在小于 $MIN_ENTRY_LIMIT 的值，规格非法",
            )
        }
        if (minEntries > maxEntries) {
            return DigestOutcome.InsufficientData(
                "条目下限 $minEntries 大于上限 $maxEntries，上下限越界；须保证下限 ≤ 上限",
            )
        }

        // 6. 近似阈 ≤ 0：距离 0 即全等，全等已被完全重复去重覆盖；阈非正无近似语义。
        if (approxThreshold <= 0) {
            return DigestOutcome.InsufficientData(
                "近似编辑距离阈为 $approxThreshold（≤ 0），规格非法；须回传正阈值",
            )
        }

        // 7. 完全重复去重：键 = 书名 + 章序 + 归一原文；同键保留次序最小（最早）者。
        val (survivors, exactRemoved) = deduplicateExact(excerpts)

        // 8. 包含关系吞并：同书同章内短条是长条子串即并入；被吞短条记入吞并清单。
        val (afterMerge, merged, longSequences) = mergeContainment(survivors)

        // 9. 近似配对：同书同章 Levenshtein ≤ 阈；两侧保留并打近似标记。
        val (afterApprox, approxPairs, flagMap) = pairApprox(afterMerge, approxThreshold)

        // 长条标记回写：吞并过短条的长条补 EXTENDED 标记；与近似标记可叠加。
        longSequences.forEach { flagMap.getValue(it) += DigestFlag.EXTENDED }

        // 10. 稳定排序：跨书字典序 → 同书章序 → 入卷次序兜底。
        val ordered = afterApprox.sortedWith(
            compareBy(
                { normalizeBook(it.bookTitle) },
                { it.chapterIndex },
                { it.sequence },
            ),
        )

        // 11. 成集下限校验：去重 / 吞并 / 配对后仍不足下限，落数据不足，不凑数。
        if (ordered.size < minEntries) {
            return DigestOutcome.InsufficientData(
                "去重吞并后成集 ${ordered.size} 条，低于下限 $minEntries 条；须上层补摘录后再汇编",
            )
        }

        // 12. 超上限截断：归一长度降序，同长按排序键兜底；截断条数留痕，不静默裁条。
        val (entries, truncated) = truncateByLength(ordered, maxEntries, flagMap)

        val digest = Digest(
            entries = entries,
            exactDuplicatesRemoved = exactRemoved,
            approxPairs = approxPairs,
            truncatedCount = truncated,
            totalInput = excerpts.size,
        )

        return when {
            merged.isNotEmpty() || approxPairs.isNotEmpty() -> {
                val notes = buildList {
                    if (merged.isNotEmpty()) add("吞并短条 ${merged.sumOf { it.swallowedCount }} 条 / ${merged.size} 组")
                    if (approxPairs.isNotEmpty()) add("近似并列 ${approxPairs.size} 对，已保留两侧待人工取舍")
                }
                DigestOutcome.PartiallyCompiled(
                    digest = digest,
                    merged = merged,
                    reason = notes.joinToString("；"),
                )
            }
            else -> DigestOutcome.Compiled(digest = digest, dropped = truncated)
        }
    }

    // ---- 内部实现 ----

    /** 完全重复去重：按（归一书名，章序，归一原文）分组，组内保留次序最小者；返回（保留条目, 剔除数）。 */
    private fun deduplicateExact(
        excerpts: List<DigestExcerpt>,
    ): Pair<List<DigestExcerpt>, Int> {
        val groups = excerpts.groupBy {
            Triple(normalizeBook(it.bookTitle), it.chapterIndex, normalize(it.text))
        }
        val out = mutableListOf<DigestExcerpt>()
        var removed = 0
        for (group in groups.values) {
            val sorted = group.sortedBy { it.sequence }
            out += sorted.first()
            removed += sorted.size - 1
        }
        return out to removed
    }

    /**
     * 包含吞并：按（书名，章序）分组，长条（归一较长者）优先，短条为其子串即被吞并；
     * 返回（存活条目, 吞并记录清单, 长条次序集，供回写 EXTENDED 标记）。
     */
    private fun mergeContainment(
        survivors: List<DigestExcerpt>,
    ): Triple<List<DigestExcerpt>, List<MergedStrip>, Set<Int>> {
        val swallowedBySequence = mutableSetOf<Int>()
        val longSequences = mutableSetOf<Int>()
        val merged = mutableListOf<MergedStrip>()

        survivors.groupBy { normalizeBook(it.bookTitle) to it.chapterIndex }.values.forEach { group ->
            // 长条优先：归一长度降序，同长按入卷次序；保证最长文本优先吞并，结果确定。
            val ordered = group.sortedWith(
                compareByDescending<DigestExcerpt> { normalize(it.text).length }.thenBy { it.sequence },
            )
            for (long in ordered) {
                if (long.sequence in swallowedBySequence) continue
                val longNorm = normalize(long.text)
                val shorts = ordered.filter { other ->
                    other.sequence != long.sequence &&
                        other.sequence !in swallowedBySequence &&
                        longNorm.contains(normalize(other.text))
                }
                if (shorts.isNotEmpty()) {
                    shorts.forEach { swallowedBySequence += it.sequence }
                    longSequences += long.sequence
                    merged += MergedStrip(
                        longBookTitle = long.bookTitle,
                        longChapterIndex = long.chapterIndex,
                        longChapterTitle = long.chapterTitle,
                        longText = long.text,
                        swallowed = shorts,
                    )
                }
            }
        }

        val alive = survivors.filterNot { it.sequence in swallowedBySequence }
        return Triple(alive, merged, longSequences)
    }

    /** 近似配对：同书同章逐对算 Levenshtein，≤ 阈成对；两侧存活并打近似标记。返回（条目, 对清单, 次序 → 标记集）。 */
    private fun pairApprox(
        alive: List<DigestExcerpt>,
        threshold: Int,
    ): Triple<List<DigestExcerpt>, List<ApproxPair>, Map<Int, MutableSet<DigestFlag>>> {
        val pairs = mutableListOf<ApproxPair>()
        val flags = mutableMapOf<Int, MutableSet<DigestFlag>>()
        alive.forEach { flags.getOrPut(it.sequence) { mutableSetOf() } }

        alive.groupBy { normalizeBook(it.bookTitle) to it.chapterIndex }.values.forEach { group ->
            for (i in group.indices) {
                for (j in i + 1 until group.size) {
                    val a = group[i]
                    val b = group[j]
                    val dist = levenshtein(normalize(a.text), normalize(b.text))
                    if (dist <= threshold) {
                        pairs += ApproxPair(
                            bookTitle = a.bookTitle,
                            chapterIndex = a.chapterIndex,
                            firstText = a.text,
                            secondText = b.text,
                            distance = dist,
                        )
                        flags.getValue(a.sequence) += DigestFlag.APPROX_PAIR
                        flags.getValue(b.sequence) += DigestFlag.APPROX_PAIR
                    }
                }
            }
        }
        return Triple(alive, pairs, flags)
    }

    /**
     * 超限截断：超 [maxEntries] 按归一长度降序选出保留者，同长按排序键兜底；选出后再按集子
     * 稳定次序落条编号；无附加标记的条目标 [DigestFlag.ORIGINAL]。返回（编号条目, 截断剔除数）。
     */
    private fun truncateByLength(
        ordered: List<DigestExcerpt>,
        maxEntries: Int,
        flagMap: Map<Int, MutableSet<DigestFlag>>,
    ): Pair<List<DigestEntry>, Int> {
        val kept = if (ordered.size <= maxEntries) {
            ordered
        } else {
            val rank = ordered.sortedWith(
                compareByDescending<DigestExcerpt> { normalize(it.text).length }
                    .thenBy { normalizeBook(it.bookTitle) }
                    .thenBy { it.chapterIndex }
                    .thenBy { it.sequence },
            )
            val keptSequences = rank.take(maxEntries).map { it.sequence }.toSet()
            ordered.filter { it.sequence in keptSequences }
        }
        val truncated = ordered.size - kept.size

        val entries = kept.mapIndexed { index, excerpt ->
            val entryFlags = flagMap.getValue(excerpt.sequence)
            val norm = normalize(excerpt.text)
            val outFlags = if (entryFlags.isEmpty()) {
                listOf(DigestFlag.ORIGINAL)
            } else {
                DigestFlag.entries.filter { it != DigestFlag.ORIGINAL && it in entryFlags }
            }
            DigestEntry(
                no = index + 1,
                bookTitle = excerpt.bookTitle.trim(),
                chapterIndex = excerpt.chapterIndex,
                chapterName = renderChapterName(excerpt.chapterIndex, excerpt.chapterTitle),
                text = excerpt.text.trim(),
                length = norm.length,
                flags = outFlags,
            )
        }
        return entries to truncated
    }

    /** 章名展示串：标题非空用标题；空标题把 0 起始序号翻成「第 N 章」，与 W80 渲染口径一致。 */
    internal fun renderChapterName(chapterIndex: Int, chapterTitle: String): String {
        val title = chapterTitle.trim()
        return if (title.isNotBlank()) title else "第 ${chapterIndex + 1} 章"
    }

    /** 文本归一：去首尾空白、删全部内部空白；空白折叠后无有效字符时返回空串。 */
    internal fun normalize(raw: String): String =
        raw.trim().filterNot { it.isWhitespace() }

    /** 书名归一：去首尾空白、剥书名号 / 角括号、删内部空白；排序键与去重键共用此口径。 */
    private fun normalizeBook(raw: String): String =
        raw.trim()
            .removeSurrounding("《", "》")
            .removeSurrounding("〈", "〉")
            .filterNot { it.isWhitespace() }

    /** Levenshtein 编辑距离（滚动两行 DP）；长度差过大直接返回长度差，不跑完整 DP。 */
    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        val lenDiff = abs(a.length - b.length)
        if (lenDiff > LEVENSHTEIN_EARLY_ABORT) return lenDiff
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val curr = IntArray(b.length + 1)
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost,
                )
            }
            prev = curr
        }
        return prev[b.length]
    }

    /** 长度差早退阈值：长度差超过此值时距离必 ≥ 长度差，无需跑完整 DP；不改距离语义，只省计算。 */
    private const val LEVENSHTEIN_EARLY_ABORT: Int = 64
}
