package io.legado.app.help.artifact

/**
 * 版本勘误对照纯函数（A 段写码期纯新增；两版正文按章对齐后做逐处字级差异）。
 *
 * ## 与 W64 引文校核、W66 章节锚点的分工（不重叠边界）
 * - W64 [QuotationProvenance]（引文校核）解决「一句引文在库内多个候选出处落在哪一层」，
 *   找的是引文出处；不做两版整书正文的逐处对照。
 * - W66 [ChapterAnchorIndex]（章节锚点）解决「标题 → 卷次 → 序号 → 稳定锚」的索引与跨版本
 *   标题对齐，产出可检索锚表；不展开正文异文，不输出增 / 删 / 改差异段。
 * - 本件只做：给定两个（可选第三个）版本的分章正文快照，按章对齐后用自实现 LCS 切出字级
 *   最小差异段（增 / 删 / 改），带前后各 N 字上下文；多版不一致并列三方表；单章差异超阈整章
 *   标记「版本差异过大」，只给统计不逐字展开。不联网、不内置全文、不引外部 diff 库。
 *
 * 边界：任一侧为空 / 章数不匹配 / 上下文负 / 差异阈负 / 版本标识缺失 / 章对齐失败，一律落
 * [ErrataResult.InsufficientData]，禁 null 兜底、禁静默降级。纯 JVM：不 import android.* / ui.*。
 */

/** 单章正文（不可变纯数据；对照函数只读它）。@param title 标题原文，配对前归一；@param body 本章正文。 */
data class ChapterBody(
    val title: String,
    val body: String,
)

/**
 * 一次版本快照。
 * @param edition 版本标识（如「中华书局点校本」）；trim 后为空即缺失，不许空串冒充齐全。
 * @param chapters 章节列表，顺序即目录顺序。
 */
data class Revision(
    val edition: String,
    val chapters: List<ChapterBody>,
)

/** 章节回指引用：结论段 / 跳过章原样带回位置与标题。@param sequence 0 起始章序号；@param title 标题；@param edition 所属版本。 */
data class ChapterRef(
    val sequence: Int,
    val title: String,
    val edition: String,
)

/** 字符区间（半开）；不变式 `0 <= start < endExclusive <= 正文长度`，纯插入 / 删除段可为零长。 */
data class CharSpan(
    val start: Int,
    val endExclusive: Int,
)

/** 差异三类：改（两侧都有字但不同）/ 增（他版多出）/ 删（底版脱落）。@param wire 中文展示名。 */
enum class EditKind(
    val wire: String,
) {
    /** 改：同位置两侧字符不同，或一段内增删交错合并为一处异文。 */
    Changed("改"),

    /** 增：底版无、他版多出的字。 */
    Inserted("增"),

    /** 删：底版有、他版脱落的字。 */
    Deleted("删"),
    ;
}

/** 三方表单条：某版本在该差异处的局部文字；两方对照时 [DiffSegment.variants] 为空。 */
data class VariantEntry(
    val edition: String,
    val text: String,
)

/**
 * 单处字级差异段：相邻增 / 删 / 改操作合并为一段，不按整句整段输出。
 * @param baseSpan 底版侧区间；纯插入为零长。@param otherSpan 他版侧区间；纯删除为零长。
 * @param contextBefore 段前 N 字上下文（底版侧零长时退回他版侧）。@param contextAfter 段后上下文（同退回规则）。
 * @param variants 第三方留痕；无第三版或三方一致为空表。
 */
data class DiffSegment(
    val chapter: ChapterRef,
    val kind: EditKind,
    val baseSpan: CharSpan,
    val otherSpan: CharSpan,
    val baseText: String,
    val otherText: String,
    val contextBefore: String,
    val contextAfter: String,
    val variants: List<VariantEntry>,
)

/** 超阈整章留痕：不逐字展开，只带统计与区间长度。@param reason 跳过原因；@param diffCharCount 本章差异字符统计。 */
data class SkippedChapter(
    val chapter: ChapterRef,
    val reason: String,
    val baseLength: Int,
    val otherLength: Int,
    val diffCharCount: Int,
)

/**
 * 对照统计快照，各计数非负，供上层汇总。
 * @param totalChapters 参与对照章总数。@param comparedChapters 实际逐字对照章数。
 * @param skippedChapters 超阈跳过数。@param segmentCount 展开差异段数。
 * @param changedCharCount 改类两侧字数合计。@param insertedCharCount 增类他版字数。@param deletedCharCount 删类底版字数。
 * @param threeWayConflictCount 第三方既不同于底版也不同于他版的处数。
 */
data class CollationStats(
    val totalChapters: Int,
    val comparedChapters: Int,
    val skippedChapters: Int,
    val segmentCount: Int,
    val changedCharCount: Int,
    val insertedCharCount: Int,
    val deletedCharCount: Int,
    val threeWayConflictCount: Int,
)

/**
 * 对照结果五态，互斥禁 null：[Collated] 全量展开；[Aligned] 部分超阈跳过；
 * [Divergent] 全部差异过大只给章级统计；[NoDiff] 逐字一致；[InsufficientData] 数据不足 / 非法。
 */
sealed interface ErrataResult {

    /** 全量对照完成：[diffs] 顺序即章序与段序。 */
    data class Collated(
        val diffs: List<DiffSegment>,
        val stats: CollationStats,
    ) : ErrataResult

    /** 部分跳过：[diffs] 已展开段，[skipped] 超阈章，二者章节互不重叠。 */
    data class Aligned(
        val diffs: List<DiffSegment>,
        val stats: CollationStats,
        val skipped: List<SkippedChapter>,
    ) : ErrataResult

    /** 整体分歧：[chapters] 全部超阈章统计清单，不得被解释为已逐字校过。 */
    data class Divergent(
        val chapters: List<SkippedChapter>,
        val stats: CollationStats,
    ) : ErrataResult

    /** 逐字一致：无差异段，[stats] 的 segmentCount 为 0。 */
    data class NoDiff(
        val stats: CollationStats,
    ) : ErrataResult

    /** 数据不足 / 输入非法：两侧快照原样带回，便于补录后重跑。 */
    data class InsufficientData(
        val reason: String,
        val base: Revision,
        val other: Revision,
        val third: Revision?,
    ) : ErrataResult
}

/** 勘误对照纯函数入口；无状态无 IO，阈值与窗口集中在常量区，分支内不散落魔法数。 */
object ErrataCollation {

    /**
     * 差异段前后上下文默认字数。为什么 4：四字带出半句语境定位异文，又不把邻近句子拖进段；
     * 窗口 0 只给段内文字。
     */
    const val DEFAULT_CONTEXT_WINDOW: Int = 4

    /**
     * 单章差异字符数默认上限；超过即整章标记「版本差异过大」。为什么 24：二十余字以上出入
     * 已超出排印 / 通假量级，多为底本不同或章节窜入，逐字展开信噪比低，交上层按章复核。
     */
    const val DEFAULT_DIFF_THRESHOLD: Int = 24

    /**
     * 对照入口。
     * @param base 底版（第一版）。@param other 他版（第二版）。@param third 可选第三版，传入即并列三方表。
     * @param contextWindow 段前后上下文字数，负值前置闸拒绝。@param diffThreshold 单章差异上限，负值前置闸拒绝。
     */
    fun collate(
        base: Revision,
        other: Revision,
        third: Revision? = null,
        contextWindow: Int = DEFAULT_CONTEXT_WINDOW,
        diffThreshold: Int = DEFAULT_DIFF_THRESHOLD,
    ): ErrataResult {
        // 前置闸顺序：版本标识 → 空表 → 章数匹配 → 参数非负 → 章对齐；命中即收口不向下折算。
        validate(base, other, third, contextWindow, diffThreshold)?.let { return it }

        val pairing = pairChapters(base, other, third) ?: return ErrataResult.InsufficientData(
            reason = "章对齐失败：标题归一后两版章节无法唯一配对（重名章或标题链条错位）",
            base = base, other = other, third = third,
        )

        val diffs = mutableListOf<DiffSegment>()
        val skipped = mutableListOf<SkippedChapter>()
        var changed = 0
        var inserted = 0
        var deleted = 0
        var threeWayConflicts = 0

        pairing.forEach { triple ->
            val ops = lcsOps(triple.baseChapter.body, triple.otherChapter.body)
            // 超阈口径按两侧非公共字符计：底版缺失位 + 他版缺失位；改类两侧都计入，
            // 不依赖回溯操作的删/增标签，避免单方向回溯把替换只记成一侧。
            val chapterDiffCount = diffCharCount(
                triple.baseChapter.body,
                triple.otherChapter.body,
            )

            if (chapterDiffCount > diffThreshold) {
                skipped.add(
                    SkippedChapter(
                        chapter = ChapterRef(triple.index, triple.baseChapter.title, base.edition),
                        reason = "版本差异过大：本章差异 $chapterDiffCount 字，超过阈值 $diffThreshold，不逐字展开",
                        baseLength = triple.baseChapter.body.length,
                        otherLength = triple.otherChapter.body.length,
                        diffCharCount = chapterDiffCount,
                    ),
                )
                return@forEach
            }

            val thirdAlignment = triple.thirdChapter?.let { alignThird(triple.baseChapter.body, triple.otherChapter.body, it.body) }
            val segments = buildSegments(
                ops = ops,
                base = triple.baseChapter.body,
                other = triple.otherChapter.body,
                contextWindow = contextWindow,
                chapterRef = ChapterRef(triple.index, triple.baseChapter.title, base.edition),
                thirdEdition = third?.edition,
                thirdAlignment = thirdAlignment,
            )
            diffs.addAll(segments)
            segments.forEach { segment ->
                when (segment.kind) {
                    EditKind.Changed -> changed += segment.baseText.length + segment.otherText.length
                    EditKind.Inserted -> inserted += segment.otherText.length
                    EditKind.Deleted -> deleted += segment.baseText.length
                }
                if (segment.variants.any { it.text != segment.baseText && it.text != segment.otherText }) {
                    threeWayConflicts += 1
                }
            }
        }

        val stats = CollationStats(
            totalChapters = pairing.size,
            comparedChapters = pairing.size - skipped.size,
            skippedChapters = skipped.size,
            segmentCount = diffs.size,
            changedCharCount = changed,
            insertedCharCount = inserted,
            deletedCharCount = deleted,
            threeWayConflictCount = threeWayConflicts,
        )

        return when {
            skipped.isEmpty() && diffs.isEmpty() -> ErrataResult.NoDiff(stats)
            skipped.isEmpty() -> ErrataResult.Collated(diffs, stats)
            // 整体分歧：多章全部超阈、无任何逐字展开段；单章超阈仍走 Aligned，章级留痕挂在 skipped 清单。
            skipped.size == pairing.size && pairing.size > 1 -> ErrataResult.Divergent(skipped, stats)
            else -> ErrataResult.Aligned(diffs, stats, skipped)
        }
    }

    /** 前置校验：任一闸命中返回 InsufficientData，全过返回 null。 */
    private fun validate(
        base: Revision,
        other: Revision,
        third: Revision?,
        contextWindow: Int,
        diffThreshold: Int,
    ): ErrataResult.InsufficientData? {
        if (base.edition.isBlank() || other.edition.isBlank()) {
            return ErrataResult.InsufficientData("版本标识缺失：底版或他版 edition 为空白，不可回指版本", base, other, third)
        }
        if (base.chapters.isEmpty() || other.chapters.isEmpty()) {
            return ErrataResult.InsufficientData("任一侧版本章节为空，无可对照正文", base, other, third)
        }
        if (base.chapters.size != other.chapters.size) {
            return ErrataResult.InsufficientData(
                "章数不匹配：底版 ${base.chapters.size} 章，他版 ${other.chapters.size} 章", base, other, third,
            )
        }
        if (third != null) {
            if (third.edition.isBlank()) {
                return ErrataResult.InsufficientData("第三方版本标识缺失：third edition 为空白", base, other, third)
            }
            if (third.chapters.size != base.chapters.size) {
                return ErrataResult.InsufficientData(
                    "章数不匹配：第三版 ${third.chapters.size} 章，底版 ${base.chapters.size} 章", base, other, third,
                )
            }
        }
        if (contextWindow < 0) {
            return ErrataResult.InsufficientData("上下文长度为负（$contextWindow），上下文窗口不可取负值", base, other, third)
        }
        if (diffThreshold < 0) {
            return ErrataResult.InsufficientData("差异阈为负（$diffThreshold），单章差异上限不可取负值", base, other, third)
        }
        return null
    }

    /** 配对中间产物：三版同章按序并列；thirdChapter 为 null 表示未传第三版。 */
    private data class ChapterTriple(
        val index: Int,
        val baseChapter: ChapterBody,
        val otherChapter: ChapterBody,
        val thirdChapter: ChapterBody?,
    )

    /**
     * 章节配对：先按归一标题唯一匹配，剩余章按目录位置兜底；任一侧重名章即失败（重名无法
     * 唯一配对，不猜归属）。第三版同按标题并入，未配上记 null。
     */
    private fun pairChapters(
        base: Revision,
        other: Revision,
        third: Revision?,
    ): List<ChapterTriple>? {
        if (hasDuplicateTitle(base.chapters) || hasDuplicateTitle(other.chapters)) return null
        if (third != null && hasDuplicateTitle(third.chapters)) return null

        val otherAvailable = other.chapters.withIndex().toMutableList()
        val thirdAvailable = third?.chapters?.withIndex()?.toMutableList()

        val paired = mutableListOf<ChapterTriple>()
        val leftoverOther = mutableListOf<Pair<Int, ChapterBody>>()
        val leftoverThird = mutableListOf<Pair<Int, ChapterBody>>()

        base.chapters.forEachIndexed { index, baseChapter ->
            val key = normalizeTitle(baseChapter.title)
            val otherHit = otherAvailable.indexOfFirst { normalizeTitle(it.value.title) == key }
            val thirdHit = thirdAvailable?.indexOfFirst { normalizeTitle(it.value.title) == key }

            val otherEntry = if (otherHit >= 0) otherAvailable.removeAt(otherHit) else null
            val thirdEntry = thirdAvailable?.let { avail ->
                if (thirdHit != null && thirdHit >= 0) avail.removeAt(thirdHit) else null
            }

            if (otherEntry == null) {
                leftoverOther.add(index to baseChapter)
            } else {
                paired.add(ChapterTriple(index, baseChapter, otherEntry.value, thirdEntry?.value))
            }
            if (thirdEntry == null && thirdAvailable != null) leftoverThird.add(index to baseChapter)
        }

        // 标题未配上的剩余章按目录位置兜底；两侧剩余数不等即链条错位，判对齐失败。
        if (leftoverOther.size != otherAvailable.size) return null
        if (thirdAvailable != null && leftoverThird.size != thirdAvailable.size) return null

        val leftovers = otherAvailable.zip(leftoverOther) { otherEntry, basePair ->
            val thirdEntry = thirdAvailable?.getOrNull(leftoverOther.indexOf(basePair))
            ChapterTriple(basePair.first, basePair.second, otherEntry.value, thirdEntry?.value)
        }
        return paired + leftovers
    }

    /** 归一标题后重名检测：同标题出现多次即无法唯一配对。 */
    private fun hasDuplicateTitle(chapters: List<ChapterBody>): Boolean {
        val keys = chapters.map { normalizeTitle(it.title) }
        return keys.size != keys.distinct().size
    }

    /**
     * 自实现 LCS 最长公共子序列对齐（不引外部 diff 库）：DP 表求 LCS 长度，回溯出保留 / 删 /
     * 增操作序列；同输入两次调用结果一致（确定性）。
     */
    internal fun lcsOps(a: String, b: String): List<EditOp> {
        val n = a.length
        val m = b.length
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) {
            for (j in 1..m) {
                dp[i][j] = if (a[i - 1] == b[j - 1]) dp[i - 1][j - 1] + 1
                else maxOf(dp[i - 1][j], dp[i][j - 1])
            }
        }
        val ops = mutableListOf<EditOp>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && a[i - 1] == b[j - 1] -> {
                    ops.add(0, EditOp.Keep(i - 1, j - 1)); i--; j--
                }
                i > 0 && (j == 0 || dp[i - 1][j] >= dp[i][j - 1]) -> {
                    ops.add(0, EditOp.Delete(i - 1)); i--
                }
                else -> {
                    ops.add(0, EditOp.Insert(j - 1)); j--
                }
            }
        }
        return ops
    }

    /** 统计一章差异字符数：底版非公共位 + 他版非公共位；改类交错段两侧都计入，供超阈判定。 */
    private fun diffCharCount(base: String, other: String): Int {
        val lcs = lcsLength(base, other)
        return (base.length - lcs) + (other.length - lcs)
    }

    /** LCS 长度（与 [lcsOps] 同一 DP 表），供两侧非公共字符计数。 */
    private fun lcsLength(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0 || m == 0) return 0
        var prev = IntArray(m + 1)
        for (i in 1..n) {
            val cur = IntArray(m + 1)
            for (j in 1..m) {
                cur[j] = if (a[i - 1] == b[j - 1]) prev[j - 1] + 1
                else maxOf(prev[j], cur[j - 1])
            }
            prev = cur
        }
        return prev[m]
    }

    /** 第三方对齐映射：底版 / 他版下标 → 挂在该位置上的第三版字符序列（脱落为空表）。 */
    private data class ThirdAlignment(
        val baseToThird: Map<Int, List<Char>>,
        val otherToThird: Map<Int, List<Char>>,
    )

    /** 第三版与底版、他版分别做 LCS，建双侧位置映射；第三版独有的增字挂到前一对应位置，供差异段取三方留痕。 */
    private fun alignThird(base: String, other: String, third: String): ThirdAlignment {
        fun alignSide(self: String): Map<Int, List<Char>> {
            val mapped = mutableMapOf<Int, MutableList<Char>>()
            var lastSelfIndex = -1
            var pendingDel = mutableListOf<Int>()
            var pendingIns = mutableListOf<Int>()

            // 同一增删交错段内，删位与第三版增字按序配对成替换对；配对不依赖 LCS 输出的删 / 增先后。
            fun flushRun() {
                val pairs = minOf(pendingDel.size, pendingIns.size)
                for (k in 0 until pairs) {
                    mapped.getOrPut(pendingDel[k]) { mutableListOf() }.add(third[pendingIns[k]])
                }
                for (k in pairs until pendingDel.size) {
                    mapped.getOrPut(pendingDel[k]) { mutableListOf() }
                }
                if (pendingIns.size > pendingDel.size) {
                    val anchor = pendingDel.lastOrNull() ?: lastSelfIndex
                    if (anchor >= 0) {
                        for (k in pairs until pendingIns.size) {
                            mapped.getOrPut(anchor) { mutableListOf() }.add(third[pendingIns[k]])
                        }
                    }
                }
                pendingDel = mutableListOf()
                pendingIns = mutableListOf()
            }

            lcsOps(self, third).forEach { op ->
                when (op) {
                    is EditOp.Keep -> {
                        flushRun()
                        mapped.getOrPut(op.baseIndex) { mutableListOf() }.add(third[op.otherIndex])
                        lastSelfIndex = op.baseIndex
                    }
                    is EditOp.Delete -> pendingDel.add(op.baseIndex)
                    is EditOp.Insert -> pendingIns.add(op.otherIndex)
                }
            }
            flushRun()
            return mapped
        }
        return ThirdAlignment(alignSide(base), alignSide(other))
    }

    /**
     * 操作序列分组为最小差异段：相邻非保留操作合并为一段，纯删 → 删、纯增 → 增、增删交错 →
     * 改；保留操作隔断段边界，保证段间不重叠。
     */
    private fun buildSegments(
        ops: List<EditOp>,
        base: String,
        other: String,
        contextWindow: Int,
        chapterRef: ChapterRef,
        thirdEdition: String?,
        thirdAlignment: ThirdAlignment?,
    ): List<DiffSegment> {
        val segments = mutableListOf<DiffSegment>()
        var runBase = mutableListOf<Int>()
        var runOther = mutableListOf<Int>()

        fun flushRun() {
            if (runBase.isEmpty() && runOther.isEmpty()) return
            val baseStart = runBase.firstOrNull() ?: runOther.first()
            val baseEndExclusive = (runBase.lastOrNull() ?: runOther.last()) + 1
            val otherStart = runOther.firstOrNull() ?: runBase.first()
            val otherEndExclusive = (runOther.lastOrNull() ?: runBase.last()) + 1

            val baseText = runBase.joinToString("") { base[it].toString() }
            val otherText = runOther.joinToString("") { other[it].toString() }
            val kind = when {
                runBase.isEmpty() -> EditKind.Inserted
                runOther.isEmpty() -> EditKind.Deleted
                else -> EditKind.Changed
            }
            val before = contextBefore(base, baseStart, contextWindow, other, otherStart)
            val after = contextAfter(base, baseEndExclusive, contextWindow, other, otherEndExclusive)
            val variants = thirdAlignment?.let { alignment ->
                val thirdText = when {
                    runBase.isNotEmpty() -> runBase.mapNotNull { alignment.baseToThird[it] }
                        .joinToString("") { it.joinToString("") }
                    else -> runOther.mapNotNull { alignment.otherToThird[it] }
                        .joinToString("") { it.joinToString("") }
                }
                listOf(VariantEntry(edition = thirdEdition ?: "", text = thirdText))
            } ?: emptyList()

            segments.add(
                DiffSegment(
                    chapter = chapterRef,
                    kind = kind,
                    baseSpan = CharSpan(baseStart, baseEndExclusive),
                    otherSpan = CharSpan(otherStart, otherEndExclusive),
                    baseText = baseText,
                    otherText = otherText,
                    contextBefore = before,
                    contextAfter = after,
                    variants = variants,
                ),
            )
            runBase = mutableListOf()
            runOther = mutableListOf()
        }

        ops.forEach { op ->
            when (op) {
                is EditOp.Keep -> flushRun()
                is EditOp.Delete -> runBase.add(op.baseIndex)
                is EditOp.Insert -> runOther.add(op.otherIndex)
            }
        }
        flushRun()
        return segments
    }

    /** 段前上下文：优先底版侧；底版侧零长区间（纯增）退回他版侧对应位置，下标夹到他版长度内。 */
    private fun contextBefore(
        base: String, baseIndex: Int, window: Int, other: String, otherIndex: Int,
    ): String {
        val useBase = baseIndex > 0
        val source = if (useBase) base else other
        val index = if (useBase) baseIndex else otherIndex.coerceAtMost(other.length)
        return source.substring(maxOf(0, index - window), index)
    }

    /** 段后上下文：优先底版侧；底版侧零长区间（纯删）退回他版侧对应位置，下标夹到他版长度内。 */
    private fun contextAfter(
        base: String, baseIndex: Int, window: Int, other: String, otherIndex: Int,
    ): String {
        val useBase = baseIndex < base.length
        val source = if (useBase) base else other
        val index = if (useBase) baseIndex else otherIndex.coerceAtMost(other.length)
        return source.substring(index, minOf(source.length, index + window))
    }

    /** 标题归一：剥空白与书名号；不做繁简 / 拼音归一（归后续消歧片）。 */
    internal fun normalizeTitle(raw: String): String =
        raw.trim()
            .filterNot { it.isWhitespace() }
            .removeSurrounding("《", "》")
            .removeSurrounding("〈", "〉")

    /** 对齐操作中间态：保留 / 删 / 增；internal 便于单测直接打中操作序列。 */
    internal sealed interface EditOp {
        /** 两侧同位置字符保留。 */
        data class Keep(val baseIndex: Int, val otherIndex: Int) : EditOp

        /** 底版有、他版脱落。 */
        data class Delete(val baseIndex: Int) : EditOp

        /** 他版多出、底版无。 */
        data class Insert(val otherIndex: Int) : EditOp
    }
}
