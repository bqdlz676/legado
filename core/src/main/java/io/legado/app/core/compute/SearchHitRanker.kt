package io.legado.app.core.compute

import kotlin.math.max
import kotlin.math.min

/**
 * 典籍全文检索命中排序与高亮切分（纯 JVM 内核，零状态、零平台依赖）。
 *
 * 为什么归 core：「哪些命中排前、命中词从哪里切到哪里」是给定命中区间、字段权重与
 * 文本长度后的纯规则判定；不读搜索索引、不读皮肤与字号谱系、不起线程。索引召回、
 * 结果列表接线、高亮墨色样式均归后置接线层，本件只出排序分数与高亮切片决策数据。
 *
 * 〔打分口径〕字段权重 × 命中次数 为底分，叠加命中密度、词位前置加权、短文优先；
 * 同分按文档 id 字典序稳定排序，保证同一输入两次调用结果一致（确定性）。
 *
 * 〔边界口径〕空查询、无命中、权重和为 0、上限非法、偏移越界、负密度、空白文档 id
 * 全部走显式 sealed 分支，禁 `null` 兜底、禁静默降级；重复命中先去重再打分。
 * 阈值与系数集中在本对象常量区，KDoc 写明依据。
 */
object SearchHitRanker {

    // ---- 打分系数常量（集中一处，禁散落魔法数） ----

    /**
     * 题名默认权重：题名命中是最强相关信号，高于正文。
     *
     * 依据：典籍检索中题名 / 篇名与查询词同面，相关性高于正文偶发出现；取值只做
     * 相对排序用，权重之间的相对差决定排序，绝对值不映射到界面展示分。
     */
    const val DEFAULT_WEIGHT_TITLE: Float = 1.3f

    /** 篇名默认权重：与题名同属结构性标题，次高权重。 */
    const val DEFAULT_WEIGHT_CHAPTER_TITLE: Float = 1.1f

    /** 正文默认权重：兜底基准权重，其余权重相对它标定。 */
    const val DEFAULT_WEIGHT_BODY: Float = 1.0f

    /** 注默认权重：夹注 / 注疏属于从属文本，权重低于正文。 */
    const val DEFAULT_WEIGHT_ANNOTATION: Float = 0.7f

    /**
     * 密度系数：把「命中次数 / 字段长度」的内部密度折算进总分。
     *
     * 依据：密度本身是个位数到零几的小量（次每字），直接相加会被字段权重压没；
     * 乘系数抬到与前置加权同量级，密度高（短文本里反复出现）的文档才排得前。
     */
    const val DENSITY_COEF: Float = 2f

    /** 词位前置加权上限：命中落在字段最开头时拿到的额外加分。 */
    const val POSITION_BONUS_MAX: Float = 0.4f

    /**
     * 短文优先参照长度（字）：字段文本短于该长度时按比例给短文加分。
     *
     * 依据：短文本里的命中语义更集中，长篇堆砌命中不应占优；参照长度取常规一页
     * 正文量级，超过该长度的文档短文加分归 0，不再继续扣。
     */
    const val SHORT_DOC_REF_LENGTH: Int = 400

    /** 短文优先加分上限：字段长度为 0 时（非法输入已在前面分支拒绝）理论上的满额。 */
    const val SHORT_DOC_BONUS_MAX: Float = 0.25f

    /** 默认结果上限：超过该上限截断为 [SearchRankResult.PartiallyRanked]，并报丢弃条数。 */
    const val DEFAULT_MAX_RESULTS: Int = 50

    /** 默认权重画像：题名 / 篇名 / 正文 / 注的基准权重，调用方可另传覆盖。 */
    val DEFAULT_WEIGHTS: WeightProfile = WeightProfile(
        title = DEFAULT_WEIGHT_TITLE,
        body = DEFAULT_WEIGHT_BODY,
        annotation = DEFAULT_WEIGHT_ANNOTATION,
        chapterTitle = DEFAULT_WEIGHT_CHAPTER_TITLE,
    )

    /**
     * 对命中列表出排序与高亮决策。
     *
     * @param query 原始查询词；空串 / 纯空白返回 [SearchRankResult.Empty]，不打分。
     * @param hits 命中列表；同一文档可跨字段多条命中，重复命中先去重。
     * @param weights 字段权重画像；四项权重之和为 0（或含负权重）返回
     *   [SearchRankResult.InsufficientData]。
     * @param maxResults 保留结果上限；小于 1 属非法上限，返回
     *   [SearchRankResult.InsufficientData]。
     * @return sealed 四态：[SearchRankResult.Ranked] /
     *   [SearchRankResult.PartiallyRanked] / [SearchRankResult.Empty] /
     *   [SearchRankResult.InsufficientData]。
     */
    fun rank(
        query: String,
        hits: List<SearchHit>,
        weights: WeightProfile = DEFAULT_WEIGHTS,
        maxResults: Int = DEFAULT_MAX_RESULTS,
    ): SearchRankResult {
        // 空查询边界：无查询词可匹配，整体信号为空，不进入打分。
        if (query.isBlank()) return SearchRankResult.Empty(query)

        // 权重非法边界：权重和为 0 时所有字段同分，排序无意义；负权重会反向打压命中，
        // 均属上层配置错误，显式拒绝而不是按 0 权重静默兜底。
        if (weights.sum() <= 0f || weights.hasNegative()) {
            return SearchRankResult.InsufficientData(
                "字段权重非法：和=${weights.sum()}，须上层回传非负且不全为 0 的权重画像",
            )
        }

        // 无命中边界：召回为空走 Empty，与空查询区分开，上层可分别展示「无结果」。
        if (hits.isEmpty()) return SearchRankResult.Empty(query)

        // 上限非法边界：保留条数小于 1 无法产出任何结果，按数据不足处理。
        if (maxResults < 1) {
            return SearchRankResult.InsufficientData(
                "结果上限非法：maxResults=$maxResults（< 1），须上层回传 ≥ 1 的上限",
            )
        }

        // 逐条校验：偏移越界、负密度、空白文档 id 属坏数据，整条拒绝并带定位原因。
        hits.firstOrNull { !it.isValid() }?.let { bad ->
            return SearchRankResult.InsufficientData(bad.validationReason())
        }

        // 重复命中去重：同文档同字段同区间只留一条，不堆叠计数、不重复切高亮。
        val unique = hits.distinctBy { Triple(it.docId, it.field, it.start to it.end) }

        // 按文档聚合打分；聚合键为文档 id，跨字段命中并入同一文档条目。
        val ranked = unique.groupBy { it.docId }
            .map { (docId, docHits) -> scoreDoc(docId, docHits, weights) }
            .sortedWith(
                compareByDescending<RankedEntry> { it.score }
                    .thenBy { it.docId },
            )

        // 截断分支：超上限只保留前 maxResults，丢弃条数与原因显式报出，不静默丢。
        if (ranked.size > maxResults) {
            val kept = ranked.take(maxResults)
            val dropped = ranked.size - maxResults
            return SearchRankResult.PartiallyRanked(
                hits = kept.toRankedHits(),
                highlight = kept.toHighlightBundles(),
                dropped = dropped,
                reason = "命中 ${ranked.size} 条超上限 $maxResults，截断保留前 $maxResults 条，丢弃 $dropped 条",
            )
        }

        return SearchRankResult.Ranked(
            hits = ranked.toRankedHits(),
            highlight = ranked.toHighlightBundles(),
        )
    }

    // ---- 内部实现 ----

    /** 文档聚合条目（打分中间态，不外露；排序后转 [RankedHit] 与高亮包）。 */
    private data class RankedEntry(
        val docId: String,
        val score: Float,
        val primaryField: HitField,
        val fieldHits: Map<HitField, List<SearchHit>>,
    )

    /** 单文档打分：字段权重底分 + 密度加权 + 词位前置 + 短文优先。 */
    private fun scoreDoc(
        docId: String,
        docHits: List<SearchHit>,
        weights: WeightProfile,
    ): RankedEntry {
        val byField = docHits.groupBy { it.field }

        val fieldScore = docHits.sumOf { weights.weight(it.field).toDouble() }.toFloat()

        // 密度取该文档各命中密度的平均；密度为索引层预算值，本件只做非负校验。
        val densityAvg = if (docHits.isEmpty()) 0f else {
            docHits.map { it.density }.average().toFloat()
        }

        // 词位前置：每个字段取最早命中，按其在字段内的位置折算前置加分，跨字段取平均。
        val positionBonus = byField.values.map { fieldHits ->
            val earliest = fieldHits.minByOrNull { it.start } ?: return@map 0f
            val len = earliest.fieldText.length.coerceAtLeast(1)
            POSITION_BONUS_MAX * (1f - earliest.start.toFloat() / len)
        }.average().toFloat()

        // 短文优先：按该文档最长字段文本折算，越短加分越多；超长文档加分归 0。
        val maxLen = byField.values.flatten().maxOfOrNull { it.fieldText.length } ?: 0
        val shortBonus = SHORT_DOC_BONUS_MAX *
            (1f - min(maxLen, SHORT_DOC_REF_LENGTH).toFloat() / SHORT_DOC_REF_LENGTH)

        val primaryField = primaryOf(byField, weights)
        val score = fieldScore + DENSITY_COEF * densityAvg + positionBonus + shortBonus

        return RankedEntry(
            docId = docId,
            score = score,
            primaryField = primaryField,
            fieldHits = byField,
        )
    }

    /** 主字段：权重 × 命中次数最大的字段；平手按枚举声明顺序取前一个，保证确定性。 */
    private fun primaryOf(
        byField: Map<HitField, List<SearchHit>>,
        weights: WeightProfile,
    ): HitField = HitField.entries.maxByOrNull { field ->
        val count = byField[field]?.size ?: 0
        weights.weight(field) * count
    } ?: HitField.Body

    /** 转排序结果行：只带文档 id、分数、主字段，切片另由高亮包携带。 */
    private fun List<RankedEntry>.toRankedHits(): List<RankedHit> = map { entry ->
        RankedHit(
            docId = entry.docId,
            score = entry.score,
            primaryField = entry.primaryField,
        )
    }

    /** 转高亮包：按文档分组，每字段一份切好的高亮段列表。 */
    private fun List<RankedEntry>.toHighlightBundles(): List<HighlightBundle> = map { entry ->
        val fieldHighlights = entry.fieldHits.map { (field, fieldHits) ->
            val text = fieldHits.first().fieldText
            val ranges = fieldHits.map { it.start to it.end }
            FieldHighlight(
                field = field,
                segments = splitHighlight(text, ranges),
            )
        }
        HighlightBundle(docId = entry.docId, highlights = fieldHighlights)
    }

    /**
     * 高亮切分：先合并区间，再按区间把字段文本切成普通段 / 高亮段。
     *
     * 合并口径：重叠区间并集；首尾相接的相邻区间也并入同一段——跨两处命中的词
     * 不从中间切开（相邻命中不拆词）。合并后区间按起点升序，段与原文下标逐字对齐。
     */
    private fun splitHighlight(text: String, ranges: List<Pair<Int, Int>>): List<HighlightSegment> {
        val merged = mergeRanges(ranges)
        val segments = mutableListOf<HighlightSegment>()
        var cursor = 0
        for ((start, end) in merged) {
            if (start > cursor) {
                segments += HighlightSegment(text.substring(cursor, start), highlight = false)
            }
            if (end > start) {
                segments += HighlightSegment(text.substring(start, end), highlight = true)
            }
            cursor = max(cursor, end)
        }
        if (cursor < text.length) {
            segments += HighlightSegment(text.substring(cursor), highlight = false)
        }
        return segments.filter { it.text.isNotEmpty() }
    }

    /** 区间合并：按起点排序，重叠或首尾相接（next.start <= current.end）并成一条。 */
    private fun mergeRanges(ranges: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
        if (ranges.isEmpty()) return emptyList()
        val sorted = ranges.sortedWith(compareBy({ it.first }, { it.second }))
        val out = mutableListOf<Pair<Int, Int>>()
        var current = sorted.first()
        for (next in sorted.drop(1)) {
            current = if (next.first <= current.second) {
                current.first to max(current.second, next.second)
            } else {
                out += current
                next
            }
        }
        out += current
        return out
    }
}

/**
 * 字段权重画像（不可变）。
 *
 * @param title 题名权重。
 * @param body 正文权重。
 * @param annotation 注权重。
 * @param chapterTitle 篇名权重。
 */
data class WeightProfile(
    val title: Float,
    val body: Float,
    val annotation: Float,
    val chapterTitle: Float,
) {
    /** 取某字段权重；字段枚举与四项参数一一对应，新增字段须在此补分支。 */
    fun weight(field: HitField): Float = when (field) {
        HitField.Title -> title
        HitField.Body -> body
        HitField.Annotation -> annotation
        HitField.ChapterTitle -> chapterTitle
    }

    /** 权重总和：用于「权重和为 0」非法分支判定。 */
    fun sum(): Float = title + body + annotation + chapterTitle

    /** 是否含负权重：负权重会反向打压命中，属上层配置错误。 */
    fun hasNegative(): Boolean =
        title < 0f || body < 0f || annotation < 0f || chapterTitle < 0f
}

/**
 * 单条检索命中（不可变；区间下标对齐字段原文）。
 *
 * @param docId 文档标识；空白属坏数据，打分前拒绝。
 * @param field 命中所属字段：题名 / 正文 / 注 / 篇名。
 * @param start 命中起始字符下标（含）。
 * @param end 命中结束字符下标（不含）。
 * @param fieldText 命中所在字段原文；高亮切分与长度折算都以它为准。
 * @param density 该字段命中密度（命中次数 / 字段长度，次每字），由索引层预算；
 *   本件只校验非负并参与打分，不自行反推。
 */
data class SearchHit(
    val docId: String,
    val field: HitField,
    val start: Int,
    val end: Int,
    val fieldText: String,
    val density: Float = 0f,
) {
    /** 合法性校验：偏移越界、空文本、负密度、空白 id 任一不满足即非法。 */
    fun isValid(): Boolean = docId.isNotBlank() &&
        fieldText.isNotEmpty() &&
        start >= 0 &&
        end > start &&
        end <= fieldText.length &&
        density >= 0f

    /** 非法原因：带文档 id、字段与越界下标，供上层回源定位坏数据。 */
    fun validationReason(): String = when {
        docId.isBlank() -> "命中文档 id 为空，须上层回传有效文档标识"
        fieldText.isEmpty() -> "文档 $docId 字段 ${field.name} 原文为空，无法计算密度与高亮"
        start < 0 -> "文档 $docId 字段 ${field.name} 起始下标 $start < 0，偏移越界"
        end <= start -> "文档 $docId 字段 ${field.name} 区间 [$start, $end) 起止倒置"
        end > fieldText.length -> "文档 $docId 字段 ${field.name} 结束下标 $end 超出原文长度 ${fieldText.length}"
        density < 0f -> "文档 $docId 字段 ${field.name} 密度 $density < 0，密度不得为负"
        else -> "文档 $docId 字段 ${field.name} 命中数据非法"
    }
}

/** 命中字段类别：题名 / 正文 / 注 / 篇名；排序与高亮按字段分别记账。 */
enum class HitField {
    /** 题名：典籍 / 书卷标题。 */
    Title,

    /** 正文：篇章主体文字。 */
    Body,

    /** 注：夹注、注疏等从属文本。 */
    Annotation,

    /** 篇名：篇章 / 回目标题。 */
    ChapterTitle,
}

/**
 * 高亮段：一段原文文本 + 是否高亮。
 *
 * @param text 段内原文切片；段与段首尾相接，合起来等于字段原文，不漏字符。
 * @param highlight `true` 为命中区间，`false` 为命中之间的普通文本。
 */
data class HighlightSegment(
    val text: String,
    val highlight: Boolean,
)

/**
 * 单字段高亮切片结果。
 *
 * @param field 所属字段。
 * @param segments 该字段文本切出的高亮段列表。
 */
data class FieldHighlight(
    val field: HitField,
    val segments: List<HighlightSegment>,
)

/**
 * 文档高亮包：一个文档跨字段的全部高亮切片。
 *
 * @param docId 文档标识，与 [RankedHit.docId] 对应。
 * @param highlights 各字段高亮切片列表。
 */
data class HighlightBundle(
    val docId: String,
    val highlights: List<FieldHighlight>,
)

/**
 * 排序结果行：文档标识、总分、主字段；高亮切片挂在 [HighlightBundle] 同文档名下。
 *
 * @param docId 文档标识。
 * @param score 总分（字段权重底分 + 密度 + 前置 + 短文折算），只用于相对排序。
 * @param primaryField 权重 × 命中次数最大的字段，供列表首选展示位。
 */
data class RankedHit(
    val docId: String,
    val score: Float,
    val primaryField: HitField,
)

/**
 * 检索排序结果（sealed 四态；每个分支携带定位信息与非空理由，供列表层逐态消费）。
 *
 * 视觉样式不在本件：高亮墨色、段间距、命中计数徽标均由后置皮肤层按切片类型取值。
 */
sealed class SearchRankResult {

    /** 正常排序：全部命中在保留上限内排完；[hits] 为排序结果行，[highlight] 为同文档高亮包。 */
    data class Ranked(
        val hits: List<RankedHit>,
        val highlight: List<HighlightBundle>,
    ) : SearchRankResult()

    /** 截断排序：命中超上限，[hits] 为保留条目，[dropped] 为丢弃条数，[reason] 说明截断口径。 */
    data class PartiallyRanked(
        val hits: List<RankedHit>,
        val highlight: List<HighlightBundle>,
        val dropped: Int,
        val reason: String,
    ) : SearchRankResult()

    /** 空查询或无命中：[query] 回传原始查询词，上层按空态分支展示。 */
    data class Empty(val query: String) : SearchRankResult()

    /** 数据不足：权重非法、上限非法、偏移越界、负密度等坏数据；[reason] 非空，带定位信息。 */
    data class InsufficientData(val reason: String) : SearchRankResult()
}
