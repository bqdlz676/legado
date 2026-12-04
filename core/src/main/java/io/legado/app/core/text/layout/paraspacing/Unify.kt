package io.legado.app.core.text.layout.paraspacing

/**
 * 归一后的单段回执：归一规格、段距是否被相邻取小、是否为标题后加空距的一段。
 *
 * @property spec 归一后的段落规格；段距行数已并入同类共享、相邻取小与标题后空距。
 * @property unified 本段段距曾与相邻不一致，被取小归一。
 * @property headingExtra 本段紧随标题之后，段距强制多一行空距。
 */
data class UnifiedPara(
    val spec: ParaSpec,
    val unified: Boolean,
    val headingExtra: Boolean,
)

/**
 * 整串段落归一结果。
 *
 * @property paras 归一后的段落序列；[empty] 时为空表。
 * @property empty 输入为空；空串允许，但必须留痕，不能把「没排到段落」当成「排完了」。
 * @property unifiedCount 段距被相邻取小归一的段数。
 * @property headingExtraCount 标题后加空距的段数。
 */
data class UnifyResult(
    val paras: List<UnifiedPara>,
    val empty: Boolean,
    val unifiedCount: Int,
    val headingExtraCount: Int,
)

/**
 * 段距归一算件：把一串段落归到统一节奏，不改正文内容、不算字行排布。
 *
 * 〔归一顺序〕
 *  1. 无效段落的不可靠维度回落到基准 [spec]，保证整串有同一兜底口径。
 *  2. 连续同类段落共享同一 gap：段内取最小段距，不许段段不同。
 *  3. 相邻两段 gap 不一致时取较小者，被改动段标 [UnifiedPara.unified]。
 *  4. HEADING 段后一段强制多一行空距，标 [UnifiedPara.headingExtra]——标题与正文之间必须留白。
 */
object Unify {

    /** 标题后追加的空距行数：标题与正文之间的最小分隔。 */
    const val HEADING_EXTRA_LINES: Int = 1

    /**
     * 归一一串段落。
     *
     * @param paras 输入段落序列；空序列标 [UnifyResult.empty]。
     * @param spec 基准统一规格：无效维度的回落口径，空输入时的留痕基准。
     */
    fun unify(paras: List<ParaSpec>, spec: ParaSpec): UnifyResult {
        if (paras.isEmpty()) {
            return UnifyResult(
                paras = emptyList(),
                empty = true,
                unifiedCount = 0,
                headingExtraCount = 0,
            )
        }

        val n = paras.size
        // 无效段的不可靠维度先回落到基准，避免坏值把整串节奏带偏。
        val resolved = paras.map { p ->
            if (!p.invalid) p else p.copy(
                kind = spec.kind,
                gapLines = spec.gapLines,
                indentChars = spec.indentChars,
                firstLineOnly = spec.firstLineOnly,
            )
        }

        val gap = resolved.map { it.gapLines.coerceAtLeast(0) }.toMutableList()
        val unified = BooleanArray(n)
        val headingExtra = BooleanArray(n)

        // 连续同类共享同一 gap：段内取最小，同类节奏不许段段不同。
        var i = 0
        while (i < n) {
            var j = i
            while (j + 1 < n && resolved[j + 1].kind == resolved[i].kind) j++
            val shared = (i..j).minOf { gap[it] }
            for (k in i..j) {
                if (gap[k] != shared) {
                    unified[k] = true
                    gap[k] = shared
                }
            }
            i = j + 1
        }

        // 相邻两段 gap 不一致取较小者；跨体裁相邻也走这条。
        for (k in 1 until n) {
            if (gap[k - 1] != gap[k]) {
                val smaller = minOf(gap[k - 1], gap[k])
                if (gap[k - 1] != smaller) {
                    gap[k - 1] = smaller
                    unified[k - 1] = true
                }
                if (gap[k] != smaller) {
                    gap[k] = smaller
                    unified[k] = true
                }
            }
        }

        // 标题后一段强制加一行空距。
        for (k in 1 until n) {
            if (resolved[k - 1].kind == ParaKind.HEADING) {
                gap[k] = gap[k] + HEADING_EXTRA_LINES
                headingExtra[k] = true
            }
        }

        val out = resolved.mapIndexed { idx, p ->
            UnifiedPara(
                spec = p.copy(gapLines = gap[idx]),
                unified = unified[idx],
                headingExtra = headingExtra[idx],
            )
        }

        return UnifyResult(
            paras = out,
            empty = false,
            unifiedCount = out.count { it.unified },
            headingExtraCount = out.count { it.headingExtra },
        )
    }
}
