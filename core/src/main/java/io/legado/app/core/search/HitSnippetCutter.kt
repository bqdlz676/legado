package io.legado.app.core.search

/**
 * 正文检索「命中片段切取与高亮区间裁决」纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：检索召回命中正文之后，结果列表每一处命中要显示哪一小段上下文、命中词在片段里
 * 落在哪几个区间、相邻命中要不要并成一条、跨段命中怎么取、侧头侧尾要不要补省略号——这些
 * 都是给定正文、命中字符偏移与目标窗宽后的纯规则判定。本件不读索引、不读皮肤与字号谱系、
 * 不起线程、不做渲染与着色；搜索词规整归 [QueryNormalizer]，书库条目召回排序归
 * [SearchRecallRanker]，本件只面向「正文 + 命中位置列表」出片段文本、片段原文起止偏移、
 * 片内高亮区间与边界留痕。
 *
 * 〔偏移口径〕命中偏移一律为**字符偏移**（0 起始，半开区间 [start, end)），与正文字符序列对齐；
 * 不按字节偏移计算，调用方若手里是字节偏移，须先自行折算成字符偏移再传入。
 *
 * 〔切窗口径〕
 * 1. 段界优先：换行（`\n` / `\r` / `\r\n`）为硬段界；句号 `。`、分号 `；` 为句内软段界。
 *    段落本身不超过窗宽时整段取走；超出窗宽才在段内按窗宽硬切，并尽量把刀口落在软段界上。
 * 2. 偏向：[HitBias.CENTER] 命中居中左右均分；[HitBias.LEADING] 命中靠前，左侧留三分之一、
 *    右侧留三分之二上下文。
 * 3. 相邻合并：同一段内、前后两处命中间距不超过 [mergeGapChars] 字符的并成一条结果，保留
 *    多段高亮；跨硬段界的命中永不合并。
 * 4. 高亮区间：重叠命中先并成一个区间，片内区间互不重叠、不越片段边界。
 * 5. 省略号只在真切掉了同段前后内容时给；贴段首 / 段尾不给。
 * 6. 刀口不得从 UTF-16 代理对（emoji、扩展区生僻字）中间切开：起点落在低代理上推后一位，
 *    终点落在高代理上前移一位。
 *
 * 〔边界〕sealed 四态：正常 [SnippetCutResult.Built] / 命中为空 [SnippetCutResult.EmptyHits] /
 * 偏移越界 [SnippetCutResult.OffsetOutOfRange] / 不可受理 [SnippetCutResult.Unacceptable]；
 * 禁 `null` 字段、禁抛异常、禁静默降级。纯函数、确定性：同一输入两次调用逐字段一致。
 */
object HitSnippetCutter {

    // ---- 参数常量（集中一处；取值依据见各条注释，规格未给的标兜底） ----

    /**
     * 默认目标窗宽（字符数）。兜底：切片-13:7 只要求「匹配文字片段用朱砂高亮」，未给行宽；
     * 任务书示例 60 字，半行多一点，既看清语境又不撑成长条。
     */
    const val DEFAULT_WINDOW_CHARS: Int = 60

    /**
     * 默认相邻命中合并阈值（字符数）：同段内两处命中间距 ≤ 该值并成一条。
     * 兜底：与 core/compute/SearchSnippetBuilder 的双侧上下文 12 字对齐，跨件口径不打架。
     */
    const val DEFAULT_MERGE_GAP_CHARS: Int = 12

    /** 硬段界字符：换行与回车；`\r\n` 整体视为一个段界，回车不进片段文本。 */
    private val HARD_BREAKS = charArrayOf('\n', '\r')

    /** 句内软段界字符：句号、分号（任务书点名两类；感叹号 / 问号未点名，不纳入以免刀口乱落）。 */
    private val SENTENCE_BREAKS = charArrayOf('。', '；')

    /**
     * 切窗入口。
     *
     * @param body 章节正文；`null` 或空串落 [SnippetCutResult.Unacceptable]
     * @param hits 命中字符偏移列表（半开区间）；空表落 [SnippetCutResult.EmptyHits]
     * @param windowChars 目标窗宽（字符数）；≤ 0 落 [SnippetCutResult.Unacceptable]
     * @param preferParagraphBoundary 是否优先按段界落刀；false 时只按窗宽硬切
     * @param bias 命中在片段内的偏向：居中或靠前
     * @param mergeGapChars 同段相邻命中合并阈值；< 0 落 [SnippetCutResult.Unacceptable]
     * @return 四态之一；Built 内片段按正文偏移升序
     */
    fun cut(
        body: String?,
        hits: List<HitOffset>,
        windowChars: Int = DEFAULT_WINDOW_CHARS,
        preferParagraphBoundary: Boolean = true,
        bias: HitBias = HitBias.CENTER,
        mergeGapChars: Int = DEFAULT_MERGE_GAP_CHARS,
    ): SnippetCutResult {
        // 边界一：正文为空，无上下文可切，属不可受理（不是命中为空）。
        if (body == null || body.isEmpty()) {
            return SnippetCutResult.Unacceptable("正文为空：无上下文可切片段")
        }
        // 边界二：窗宽 ≤ 0，一条字符都留不下，配置非法直接拒绝。
        if (windowChars <= 0) {
            return SnippetCutResult.Unacceptable("窗宽非法：windowChars=$windowChars（须 ≥ 1）")
        }
        // 边界三：合并阈值为负，间距比较口径不成立。
        if (mergeGapChars < 0) {
            return SnippetCutResult.Unacceptable("合并阈值非法：mergeGapChars=$mergeGapChars（须 ≥ 0）")
        }
        // 边界四：命中列表为空，与「有正文但未召回」区分开，交上层出空态提示。
        if (hits.isEmpty()) {
            return SnippetCutResult.EmptyHits("命中偏移列表为空，无片段可切")
        }
        // 边界五：逐条校验偏移；首条越界即拒绝，带坏区间与原因回源，不猜意图。
        val bad = hits.firstOrNull { !it.isValid(body.length) }
        if (bad != null) {
            return SnippetCutResult.OffsetOutOfRange(bad.validationReason(body.length), bad)
        }

        val normalized = normalizeHits(hits)
        val clusters = cluster(normalized, mergeGapChars, body)
        val snippets = clusters.map {
            buildSnippet(body, it, windowChars, preferParagraphBoundary, bias)
        }
        return SnippetCutResult.Built(snippets = snippets, totalHits = hits.size)
    }

    // ---- 内部实现 ----

    /** 命中归一：按起点升序；起点落在前一区间内（重叠）则并成一条，记并入条数。 */
    private fun normalizeHits(hits: List<HitOffset>): List<MergedHit> {
        val sorted = hits.sortedWith(compareBy({ it.start }, { it.end }))
        val out = mutableListOf<MergedHit>()
        for (hit in sorted) {
            val last = out.lastOrNull()
            if (last != null && hit.start < last.end) {
                out[out.lastIndex] = last.copy(
                    end = maxOf(last.end, hit.end),
                    count = last.count + 1,
                )
            } else {
                out += MergedHit(hit.start, hit.end, 1)
            }
        }
        return out
    }

    /** 聚类：同硬段界内、间距 ≤ 阈值并入一簇；跨段永不合并。 */
    private fun cluster(
        hits: List<MergedHit>,
        gap: Int,
        body: String,
    ): List<List<MergedHit>> {
        val out = mutableListOf<MutableList<MergedHit>>()
        var current = mutableListOf<MergedHit>()
        var currentEnd = -1
        var currentParaStart = -1
        for (hit in hits) {
            val paraStart = paragraphOf(body, hit.start).first
            if (current.isEmpty()) {
                current += hit
                currentEnd = hit.end
                currentParaStart = paraStart
            } else if (paraStart == currentParaStart && hit.start - currentEnd <= gap) {
                current += hit
                currentEnd = maxOf(currentEnd, hit.end)
            } else {
                out += current
                current = mutableListOf(hit)
                currentEnd = hit.end
                currentParaStart = paraStart
            }
        }
        if (current.isNotEmpty()) out += current
        return out
    }

    /** 单簇片段：整段直取 / 窗宽切取 / 段界落刀 / 代理对保护 / 高亮映射。 */
    private fun buildSnippet(
        body: String,
        cluster: List<MergedHit>,
        windowChars: Int,
        preferBoundary: Boolean,
        bias: HitBias,
    ): CutSnippet {
        val hitStart = cluster.minOf { it.start }
        val hitEnd = cluster.maxOf { it.end }
        val (paraStart, paraEnd) = paragraphOf(body, hitStart)

        // 段长是否超窗宽：超出即在段内按窗宽硬切，片段留截断痕。
        val paragraphOverflowsWindow = paraEnd - paraStart > windowChars

        // 整段口径：段长不超窗宽且允许段界优先 → 整段取走，无省略、无截断。
        if (preferBoundary && !paragraphOverflowsWindow) {
            val text = body.substring(paraStart, paraEnd)
            return CutSnippet(
                text = text,
                sourceStart = paraStart,
                sourceEnd = paraEnd,
                highlights = mapHighlights(cluster, paraStart),
                leadingEllipsis = false,
                trailingEllipsis = false,
                wholeParagraph = true,
                truncatedByWindow = false,
                mergedHitCount = cluster.sumOf { it.count },
            )
        }

        // 原始窗口：命中块完整保留，两侧上下文按偏向分配。
        val hitLen = hitEnd - hitStart
        val side = (windowChars - hitLen).coerceAtLeast(0)
        val left: Int
        val right: Int
        when (bias) {
            HitBias.CENTER -> {
                left = side / 2
                right = side - left
            }
            HitBias.LEADING -> {
                left = side / 3
                right = side - left
            }
        }
        var winStart = hitStart - left
        var winEnd = hitEnd + right

        // 贴段首补偿：左侧不足缺多少右侧补多少；贴段尾反向补偿。
        if (winStart < paraStart) {
            val deficit = paraStart - winStart
            winStart = paraStart
            winEnd += deficit
        }
        if (winEnd > paraEnd) {
            val deficit = winEnd - paraEnd
            winEnd = paraEnd
            winStart -= deficit
        }
        winStart = winStart.coerceIn(paraStart, paraEnd)
        winEnd = winEnd.coerceIn(winStart, paraEnd)

        // 窗宽硬切：保留命中块，两侧按余量收窄；收窄即留截断痕。
        var truncated = false
        if (winEnd - winStart > windowChars) {
            truncated = true
            val avail = (windowChars - hitLen).coerceAtLeast(0)
            val leftRoom = hitStart - winStart
            val rightRoom = winEnd - hitEnd
            val leftCut = minOf(leftRoom, avail / 2)
            val rightCut = avail - leftCut
            winStart = hitStart - leftCut
            winEnd = hitEnd + rightCut
            winStart = winStart.coerceIn(paraStart, paraEnd)
            winEnd = winEnd.coerceIn(winStart, paraEnd)
        }

        // 软段界落刀（未被硬切时才做）：刀口尽量贴到句号 / 分号之后，且不把命中块甩出窗口。
        if (preferBoundary && !truncated) {
            val lastBreak = lastSentenceBreak(body, paraStart, hitStart)
            if (lastBreak >= 0) {
                val candidate = lastBreak + 1
                if (candidate > winStart && hitStart - candidate <= windowChars) {
                    winStart = candidate
                }
            }
            val nextBreak = nextSentenceBreak(body, hitEnd, paraEnd)
            if (nextBreak >= 0) {
                val candidate = nextBreak + 1
                if (candidate < winEnd && candidate - hitStart <= windowChars) {
                    winEnd = candidate
                }
            }
        }

        // 代理对保护：起点落在低代理上前移越过；终点落在高代理上前移一位，绝不开半对。
        winStart = safeStart(body, winStart)
        winEnd = safeEnd(body, winEnd)
        if (winEnd <= winStart) {
            winStart = hitStart
            winEnd = hitEnd
        }

        val text = body.substring(winStart, winEnd)
        // 省略号只在真切掉同段前后内容时给；贴段首 / 段尾恒为 false。
        val leadingEllipsis = winStart > paraStart
        val trailingEllipsis = winEnd < paraEnd

        return CutSnippet(
            text = text,
            sourceStart = winStart,
            sourceEnd = winEnd,
            highlights = mapHighlights(cluster, winStart),
            leadingEllipsis = leadingEllipsis,
            trailingEllipsis = trailingEllipsis,
            wholeParagraph = false,
            truncatedByWindow = paragraphOverflowsWindow,
            mergedHitCount = cluster.sumOf { it.count },
        )
    }

    /** 定位命中所在硬段界区间 [paraStart, paraEnd)；单段无界时回正文首尾。 */
    private fun paragraphOf(body: String, index: Int): Pair<Int, Int> {
        var start = index
        while (start > 0 && body[start - 1] !in HARD_BREAKS) start--
        var end = index
        while (end < body.length && body[end] !in HARD_BREAKS) end++
        return start to end
    }

    /** 向前找最近一个软段界（不含命中起点本身）；找不到返回 -1。 */
    private fun lastSentenceBreak(body: String, from: Int, to: Int): Int {
        for (i in to - 1 downTo from) {
            if (body[i] in SENTENCE_BREAKS) return i
        }
        return -1
    }

    /** 向后找最近一个软段界（不含命中终点本身）；找不到返回 -1。 */
    private fun nextSentenceBreak(body: String, from: Int, to: Int): Int {
        for (i in from until to) {
            if (body[i] in SENTENCE_BREAKS) return i
        }
        return -1
    }

    /** 起点安全化：落在低代理（半对后半）上时推后一位，把开半对留给起点外侧。 */
    private fun safeStart(body: String, index: Int): Int {
        if (index in 1 until body.length && body[index].isLowSurrogate()) return index + 1
        return index
    }

    /** 终点安全化：终点前一字是高代理（半对前半）时前移一位，绝不在高代理后收口。 */
    private fun safeEnd(body: String, index: Int): Int {
        if (index in 1..body.length && body[index - 1].isHighSurrogate()) return index - 1
        return index
    }

    /** 高亮区间映射：原文偏移 → 片段相对偏移；区间顺序按起点升序。 */
    private fun mapHighlights(cluster: List<MergedHit>, windowStart: Int): List<CutHighlight> =
        cluster.sortedBy { it.start }.map {
            CutHighlight(
                start = it.start - windowStart,
                end = it.end - windowStart,
                sourceStart = it.start,
                sourceEnd = it.end,
            )
        }

    /** 内部中间态：归一 / 合并后的命中区间，count 记并入原始命中条数，不外露。 */
    private data class MergedHit(
        val start: Int,
        val end: Int,
        val count: Int,
    )
}

/**
 * 一条命中偏移（不可变；字符偏移，半开区间）。
 *
 * @param start 命中起始字符偏移（含），≥ 0
 * @param end 命中结束字符偏移（不含），> start 且 ≤ 正文长度
 */
data class HitOffset(
    val start: Int,
    val end: Int,
) {
    /** 合法性：负起点、起止倒置、结束越界任一不满足即非法。 */
    fun isValid(bodyLength: Int): Boolean =
        start >= 0 && end > start && end <= bodyLength

    /** 非法原因：带越界偏移与正文长度，供上层回源定位坏数据。 */
    fun validationReason(bodyLength: Int): String = when {
        start < 0 -> "命中起始偏移 $start < 0，偏移越界"
        end <= start -> "命中区间 [$start, $end) 起止倒置"
        end > bodyLength -> "命中结束偏移 $end 超出正文长度 $bodyLength"
        else -> "命中数据非法"
    }
}

/** 命中在片段内的偏向口径；新增偏向须同步 [HitSnippetCutter.buildSnippet] 的左右分配。 */
enum class HitBias {
    /** 命中居中：窗宽余量左右均分。 */
    CENTER,

    /** 命中靠前：左侧留三分之一余量，右侧留三分之二，后文上下文更足。 */
    LEADING,
}

/**
 * 一条切好的检索片段（不可变纯数据；文本与高亮下标逐字对齐）。
 *
 * @param text 片段文本，原文原样，不含省略号字符（省略号由渲染层按标志补）
 * @param sourceStart 片段在原文的起始字符偏移（含）
 * @param sourceEnd 片段在原文的结束字符偏移（不含）
 * @param highlights 片内高亮区间列表（相对偏移，半开，互不重叠、不越界）
 * @param leadingEllipsis 左侧真切掉了同段内容，渲染层在段首补省略号
 * @param trailingEllipsis 右侧真切掉了同段内容，渲染层在段尾补省略号
 * @param wholeParagraph 本片段是否整段取走（整段时两侧省略号恒 false）
 * @param truncatedByWindow 本片段是否被窗宽硬切收窄过
 * @param mergedHitCount 并入本片段的原始命中条数；1 为单命中，>1 为相邻 / 重叠并入
 */
data class CutSnippet(
    val text: String,
    val sourceStart: Int,
    val sourceEnd: Int,
    val highlights: List<CutHighlight>,
    val leadingEllipsis: Boolean,
    val trailingEllipsis: Boolean,
    val wholeParagraph: Boolean,
    val truncatedByWindow: Boolean,
    val mergedHitCount: Int,
)

/**
 * 片段内一条高亮区间（已合并；相对偏移对齐 [CutSnippet.text]）。
 *
 * @param start 片内高亮起始偏移（含）
 * @param end 片内高亮结束偏移（不含）
 * @param sourceStart 对应原文起始偏移（含），供点击回跳定位
 * @param sourceEnd 对应原文结束偏移（不含）
 */
data class CutHighlight(
    val start: Int,
    val end: Int,
    val sourceStart: Int,
    val sourceEnd: Int,
)

/**
 * 切窗结论（sealed 四态；每个分支携带非空原因或计数，供列表层逐态消费）。
 * 视觉样式不在本件：高亮墨色、省略号字形、段间距均由后置皮肤 / 接线层取值。
 */
sealed interface SnippetCutResult {

    /** 正常切取：[snippets] 按正文偏移升序；[totalHits] 为纳入的原始命中条数。 */
    data class Built(
        val snippets: List<CutSnippet>,
        val totalHits: Int,
    ) : SnippetCutResult

    /** 命中为空：传入偏移列表为空；与「有正文无召回」的上层空态提示分工。 */
    data class EmptyHits(val reason: String) : SnippetCutResult

    /** 偏移越界：负起点 / 起止倒置 / 结束超正文长度；[bad] 为首个坏区间。 */
    data class OffsetOutOfRange(
        val reason: String,
        val bad: HitOffset,
    ) : SnippetCutResult

    /** 不可受理：正文为空、窗宽或合并阈值配置非法；带非空原因，不夹取兜底。 */
    data class Unacceptable(val reason: String) : SnippetCutResult
}
