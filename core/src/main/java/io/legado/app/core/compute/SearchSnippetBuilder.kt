package io.legado.app.core.compute

/**
 * 典籍全文检索片段生成与高亮区间切分（纯 JVM 内核，零状态、零平台依赖）。
 *
 * 为什么归 core：「命中词前后留几个字、片段从哪里切到哪里、哪些命中并成一段高亮」
 * 是给定正文、命中区间与上下文长度后的纯规则判定；本件不读搜索索引、不读皮肤与
 * 字号谱系、不起线程。索引召回、结果列表接线、高亮墨色样式均归后置接线层，本件
 * 只出片段文本、片段内高亮下标列表与边界标记决策数据。
 *
 * 〔与 W42 [SearchHitRanker] 的分工〕W42 负责检索排序：字段权重打分、命中密度、
 * 词位前置、短文优先、同文档命中去重，决定「哪些命中排前」；本件只负责片段与
 * 高亮区间：围绕 W42 已排序、已去重后的命中区间切上下文、合并相邻命中、跨段切分、
 * 超上限截断。本件不打分、不去重、不排序，区间顺序按正文下标升序；排序分与去重
 * 口径一律以 W42 为准。
 *
 * 〔片段口径〕每个命中块左右各留 [contextChars] 字上下文；一侧贴章首 / 章末不足时
 * 从另一侧补足。片段跨段落（`\n` 为段界）时按段切分，段间保留 [PARAGRAPH_MARKER]
 * 段界标记，命中下标在拼接文本上逐字对齐。
 *
 * 〔合并口径〕同片段内重叠或首尾相接的命中并入同一高亮区间，记并入条数
 * [SnippetHighlight.mergedCount]；不相接的各自成段，不跨词切开。
 *
 * 〔边界口径〕正文空、命中词空白、上下文 / 字数上限 / 条数上限 ≤ 0、下标越界，全部走
 * [SnippetResult.InsufficientData] 显式分支，禁 `null` 兜底、禁静默降级；阈值集中常量区。
 */
object SearchSnippetBuilder {

    // ---- 片段参数常量（集中一处，禁散落魔法数） ----

    /**
     * 默认上下文长度（字）：命中词前后各留参照字数。依据：十二字约半行，既看清语境
     * 又不撑成长段；章首 / 章末不足时由另一侧补足。
     */
    const val DEFAULT_CONTEXT_CHARS: Int = 12

    /** 默认单片段字数上限（字）：超出后保留命中块完整、两侧收窄并在截断侧标省略。 */
    const val DEFAULT_MAX_SNIPPET_CHARS: Int = 80

    /** 默认片段条数上限：超出后只保留前 [DEFAULT_MAX_SNIPPETS] 条并报丢弃条数。 */
    const val DEFAULT_MAX_SNIPPETS: Int = 10

    /**
     * 段界标记：跨段拼接时两段之间插入的可见标记。依据：渲染层据此换行 / 留段距；
     * 标记占固定长度，下标映射一并计入偏移，保证高亮与片段文本逐字对齐。
     */
    const val PARAGRAPH_MARKER: String = "¶"

    /** 省略号标记：截断侧由渲染层补出的省略号；本件只记截断标志，不把字符塞进片段文本。 */
    const val ELLIPSIS: String = "…"

    /**
     * 围绕命中列表生成检索片段。
     *
     * @param body 章节正文；空串返回 [SnippetResult.InsufficientData]，不切片段。
     * @param query 原始查询词；空白属上层查询缺失，返回 [SnippetResult.InsufficientData]。
     * @param hits 命中区间列表；区间下标对齐 [body] 字符序列（起始含、结束不含）。
     * @param contextChars 命中前后参照字数；≤ 0 属配置非法，返回数据不足分支。
     * @param maxSnippetChars 单片段字数上限；≤ 0 属配置非法，返回数据不足分支。
     * @param maxSnippets 片段条数上限；≤ 0 属配置非法，返回数据不足分支。
     * @return sealed 四态：[SnippetResult.Built] / [SnippetResult.Merged] /
     *   [SnippetResult.Truncated] / [SnippetResult.InsufficientData]。
     */
    fun build(
        body: String,
        query: String,
        hits: List<SnippetHitRange>,
        contextChars: Int = DEFAULT_CONTEXT_CHARS,
        maxSnippetChars: Int = DEFAULT_MAX_SNIPPET_CHARS,
        maxSnippets: Int = DEFAULT_MAX_SNIPPETS,
    ): SnippetResult {
        // 边界分支一：正文为空，无上下文可切，整体信号为空。
        if (body.isEmpty()) {
            return SnippetResult.InsufficientData("正文为空，无上下文可切片段")
        }

        // 边界分支二：命中词空白，属上层查询缺失；不拿空白词去反推命中。
        if (query.isBlank()) {
            return SnippetResult.InsufficientData("命中词为空，须上层回传非空白查询词")
        }

        // 边界分支三：上下文长度 ≤ 0，片段只剩命中词本身，上下文口径不成立。
        if (contextChars <= 0) {
            return SnippetResult.InsufficientData(
                "上下文长度非法：contextChars=$contextChars（≤ 0），须 ≥ 1",
            )
        }

        // 边界分支四：单片段字数上限 ≤ 0，无法保留任何字符，按配置非法拒绝。
        if (maxSnippetChars <= 0) {
            return SnippetResult.InsufficientData(
                "片段字数上限非法：maxSnippetChars=$maxSnippetChars（≤ 0），须 ≥ 1",
            )
        }

        // 边界分支五：片段条数上限 ≤ 0，一条片段都留不下，按配置非法拒绝。
        if (maxSnippets <= 0) {
            return SnippetResult.InsufficientData(
                "片段条数上限非法：maxSnippets=$maxSnippets（≤ 0），须 ≥ 1",
            )
        }

        // 边界分支六：逐条校验命中下标；首条越界即拒绝，带定位原因回源。
        hits.firstOrNull { !it.isValid(body.length) }?.let { bad ->
            return SnippetResult.InsufficientData(bad.validationReason(body.length))
        }

        // 无命中：出空片段列表 Built，与 W42 的 Empty 空态分工——空态展示归排序层，
        // 本件只保证不崩、不出空片段。
        if (hits.isEmpty()) {
            return SnippetResult.Built(emptyList(), hits = 0)
        }

        // 排序：按下标升序是聚类与确定性的基础；同起点按结束下标次序，保证同输入两次调用一致。
        val sorted = hits.sortedWith(compareBy({ it.start }, { it.end }))
        val clusters = clusterHits(sorted, contextChars)

        // 片段条数截断：超上限只保留前 maxSnippets 条，丢弃条数写进结果原因，不静默丢。
        var truncated = false
        var droppedSnippets = 0
        val keptClusters = if (clusters.size > maxSnippets) {
            truncated = true
            droppedSnippets = clusters.size - maxSnippets
            clusters.take(maxSnippets)
        } else {
            clusters
        }

        val built = keptClusters.map { cluster ->
            buildSnippet(body, cluster, contextChars, maxSnippetChars)
        }
        truncated = truncated || built.any { it.charTruncated }

        val snippets = built.map { entry ->
            Snippet(
                text = entry.text,
                highlights = entry.highlights,
                paragraphCount = entry.paragraphCount,
                leadingEllipsis = entry.leadingEllipsis,
                trailingEllipsis = entry.trailingEllipsis,
            )
        }

        val mergedIntervals = snippets.flatMap { it.highlights }.count { it.mergedCount > 1 }

        // 状态归类优先级：数据不足 > 条数 / 字数截断 > 相邻合并 > 正常。截断优先于
        // 合并报出，因为截断影响片段可见性；合并只影响高亮区间数，原因串里另记。
        return when {
            truncated -> SnippetResult.Truncated(
                snippets = snippets,
                reason = reasonForTruncation(built, droppedSnippets, mergedIntervals),
            )
            mergedIntervals > 0 -> SnippetResult.Merged(
                snippets = snippets,
                merged = mergedIntervals,
                reason = "片段内相邻 / 重叠命中并入 $mergedIntervals 个高亮区间",
            )
            else -> SnippetResult.Built(snippets = snippets, hits = hits.size)
        }
    }

    // ---- 内部实现 ----

    /** 命中聚类：展开窗口与当前簇窗口相接的并入同一片段，否则另起一簇。 */
    private fun clusterHits(
        sorted: List<SnippetHitRange>,
        contextChars: Int,
    ): List<List<SnippetHitRange>> {
        val out = mutableListOf<MutableList<SnippetHitRange>>()
        var current = mutableListOf<SnippetHitRange>()
        var currentRight = -1
        for (hit in sorted) {
            if (current.isEmpty()) {
                current.add(hit)
                currentRight = hit.end + contextChars
            } else if (hit.start - contextChars <= currentRight) {
                current.add(hit)
                currentRight = maxOf(currentRight, hit.end + contextChars)
            } else {
                out += current
                current = mutableListOf(hit)
                currentRight = hit.end + contextChars
            }
        }
        if (current.isNotEmpty()) out += current
        return out
    }

    /** 单簇片段：窗口补偿、字数截断、跨段切分、区间合并与下标映射。 */
    private fun buildSnippet(
        body: String,
        cluster: List<SnippetHitRange>,
        contextChars: Int,
        maxSnippetChars: Int,
    ): BuiltSnippetEntry {
        val hitStart = cluster.minOf { it.start }
        val hitEnd = cluster.maxOf { it.end }

        // 未补偿的展开窗口：左右各留 contextChars。
        val rawLeft = hitStart - contextChars
        val rawRight = hitEnd + contextChars

        // 章首补偿：左侧贴边不足，缺多少右侧补多少。
        var winStart = rawLeft
        var winEnd = rawRight
        if (winStart < 0) {
            winEnd += -winStart
            winStart = 0
        }
        // 章末补偿：右侧贴边不足，缺多少左侧补多少。
        if (winEnd > body.length) {
            winStart -= winEnd - body.length
            winEnd = body.length
        }
        winStart = winStart.coerceIn(0, body.length)
        winEnd = winEnd.coerceIn(winStart, body.length)

        var leadingEllipsis = false
        var trailingEllipsis = false
        var charTruncated = false

        // 字数截断：保留命中块完整不动，两侧上下文按余量收窄；收窄后仍贴边则以边为准。
        if (winEnd - winStart > maxSnippetChars) {
            val hitLen = hitEnd - hitStart
            val sideBudget = (maxSnippetChars - hitLen).coerceAtLeast(0)
            val leftRoom = hitStart - winStart
            val rightRoom = winEnd - hitEnd
            var newStart = hitStart - minOf(leftRoom, sideBudget / 2)
            var newEnd = newStart + maxSnippetChars
            if (newEnd > body.length) {
                newEnd = body.length
                newStart = (newEnd - maxSnippetChars).coerceAtLeast(0)
            }
            newStart = newStart.coerceAtLeast(0)
            // 省略标志：收窄后的起点越过原始展开窗口的左侧（且原始左侧未贴章首）才算左截断。
            leadingEllipsis = newStart > rawLeft.coerceAtLeast(0)
            trailingEllipsis = newEnd < rawRight.coerceAtMost(body.length)
            winStart = newStart
            winEnd = newEnd
            charTruncated = true
        }

        val windowText = body.substring(winStart, winEnd)
        val pieces = splitParagraphs(windowText, winStart)
        val snippetText = pieces.joinToString(PARAGRAPH_MARKER) { it.text }

        val merged = mergeIntervals(cluster)
        val highlights = merged.map { interval ->
            SnippetHighlight(
                snippetStart = mapOffset(pieces, snippetText.length, interval.start),
                snippetEnd = mapOffset(pieces, snippetText.length, interval.end),
                originalStart = interval.start,
                originalEnd = interval.end,
                mergedCount = interval.count,
            )
        }

        return BuiltSnippetEntry(
            text = snippetText,
            highlights = highlights,
            paragraphCount = pieces.count { it.text.isNotEmpty() },
            leadingEllipsis = leadingEllipsis,
            trailingEllipsis = trailingEllipsis,
            charTruncated = charTruncated,
        )
    }

    /** 按 `\n` 切段；空段保留在表内保证下标映射连续，段界计数只数非空段。 */
    private fun splitParagraphs(text: String, base: Int): List<Piece> {
        val out = mutableListOf<Piece>()
        var segStart = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                out += Piece(text.substring(segStart, i), base + segStart, base + i)
                segStart = i + 1
            }
        }
        out += Piece(text.substring(segStart), base + segStart, base + text.length)
        return out
    }

    /** 合并同簇区间：重叠或首尾相接（next.start <= current.end）并成一条，记并入条数。 */
    private fun mergeIntervals(cluster: List<SnippetHitRange>): List<MergedInterval> {
        val sorted = cluster.sortedWith(compareBy({ it.start }, { it.end }))
        val out = mutableListOf<MergedInterval>()
        var curStart = sorted.first().start
        var curEnd = sorted.first().end
        var count = 1
        for (next in sorted.drop(1)) {
            if (next.start <= curEnd) {
                curEnd = maxOf(curEnd, next.end)
                count += 1
            } else {
                out += MergedInterval(curStart, curEnd, count)
                curStart = next.start
                curEnd = next.end
                count = 1
            }
        }
        out += MergedInterval(curStart, curEnd, count)
        return out
    }

    /** 正文下标 → 拼接后片段文本下标；段界标记长度计入偏移，越出窗口回片段末尾。 */
    private fun mapOffset(pieces: List<Piece>, snippetLength: Int, original: Int): Int {
        var cursor = 0
        for (piece in pieces) {
            if (original <= piece.origEnd) {
                return cursor + (original - piece.origStart).coerceAtLeast(0)
            }
            cursor += piece.text.length + PARAGRAPH_MARKER.length
        }
        return snippetLength
    }

    /** 截断原因：条数丢弃与字数收窄分别写清，合并条数附带报出，供上层回源。 */
    private fun reasonForTruncation(
        built: List<BuiltSnippetEntry>,
        droppedSnippets: Int,
        mergedIntervals: Int,
    ): String {
        val charCut = built.count { it.charTruncated }
        val parts = mutableListOf<String>()
        if (droppedSnippets > 0) {
            parts += "片段超条数上限，丢弃 $droppedSnippets 条"
        }
        if (charCut > 0) {
            parts += "$charCut 个片段超字数上限，保留命中块后两侧收窄并标省略"
        }
        if (mergedIntervals > 0) {
            parts += "其中 $mergedIntervals 个高亮区间由相邻命中并入"
        }
        return parts.joinToString("；")
    }

    /** 段落切片（内部中间态，不外露）：片段文本 + 在正文中的起止下标。 */
    private data class Piece(
        val text: String,
        val origStart: Int,
        val origEnd: Int,
    )

    /** 合并后区间（内部中间态，不外露）：正文起止下标 + 并入原始命中条数。 */
    private data class MergedInterval(
        val start: Int,
        val end: Int,
        val count: Int,
    )

    /** 单片段构建结果（内部中间态，不外露）；charTruncated 供结果态归类用。 */
    private data class BuiltSnippetEntry(
        val text: String,
        val highlights: List<SnippetHighlight>,
        val paragraphCount: Int,
        val leadingEllipsis: Boolean,
        val trailingEllipsis: Boolean,
        val charTruncated: Boolean,
    )
}

/**
 * 单条命中区间（不可变；下标对齐正文字符序列，起始含、结束不含）。
 *
 * @param start 命中起始字符下标（含）。
 * @param end 命中结束字符下标（不含）。
 */
data class SnippetHitRange(
    val start: Int,
    val end: Int,
) {
    /** 合法性校验：负起点、起止倒置、结束越界任一不满足即非法。 */
    fun isValid(bodyLength: Int): Boolean =
        start >= 0 && end > start && end <= bodyLength

    /** 非法原因：带越界下标与正文长度，供上层回源定位坏数据。 */
    fun validationReason(bodyLength: Int): String = when {
        start < 0 -> "命中起始下标 $start < 0，偏移越界"
        end <= start -> "命中区间 [$start, $end) 起止倒置"
        end > bodyLength -> "命中结束下标 $end 超出正文长度 $bodyLength"
        else -> "命中数据非法"
    }
}

/**
 * 片段内一条高亮区间（已合并；下标对齐 [Snippet.text] 拼接后的片段文本）。
 *
 * @param snippetStart 片段内高亮起始下标（含）。
 * @param snippetEnd 片段内高亮结束下标（不含）。
 * @param originalStart 对应正文起始下标（含），供点击回跳章节定位。
 * @param originalEnd 对应正文结束下标（不含）。
 * @param mergedCount 并入本区间的原始命中条数；1 表示未合并，>1 为相邻 / 重叠命中并入。
 */
data class SnippetHighlight(
    val snippetStart: Int,
    val snippetEnd: Int,
    val originalStart: Int,
    val originalEnd: Int,
    val mergedCount: Int,
)

/**
 * 一个检索片段（不可变纯数据；文本与高亮下标逐字对齐）。
 *
 * @param text 片段拼接文本；跨段处以 [SearchSnippetBuilder.PARAGRAPH_MARKER] 分隔。
 * @param highlights 片段内高亮区间列表，按片段内下标升序。
 * @param paragraphCount 片段覆盖的非空段落数；1 为单段，>1 为跨段片段。
 * @param leadingEllipsis 左侧被字数截断，渲染层在段首补省略号。
 * @param trailingEllipsis 右侧被字数截断，渲染层在段尾补省略号。
 */
data class Snippet(
    val text: String,
    val highlights: List<SnippetHighlight>,
    val paragraphCount: Int,
    val leadingEllipsis: Boolean,
    val trailingEllipsis: Boolean,
)

/**
 * 检索片段结果（sealed 四态；每个分支携带非空理由或计数，供列表层逐态消费）。
 *
 * 视觉样式不在本件：高亮墨色、段间距、省略号字形均由后置皮肤层按片段类型取值。
 */
sealed class SnippetResult {

    /** 正常构建：全部命中在条数与字数上限内，无相邻合并。[hits] 为纳入片段的原始命中条数。 */
    data class Built(
        val snippets: List<Snippet>,
        val hits: Int,
    ) : SnippetResult()

    /** 相邻 / 重叠命中合并：[merged] 为并入多条原始命中的高亮区间数，[reason] 说明合并口径。 */
    data class Merged(
        val snippets: List<Snippet>,
        val merged: Int,
        val reason: String,
    ) : SnippetResult()

    /** 截断：片段条数超上限或单片段超字数上限；[reason] 写明丢弃条数与收窄口径。 */
    data class Truncated(
        val snippets: List<Snippet>,
        val reason: String,
    ) : SnippetResult()

    /** 数据不足：正文空、命中词空、上下文 / 上限非法、下标越界等坏数据；[reason] 非空带定位。 */
    data class InsufficientData(val reason: String) : SnippetResult()
}
