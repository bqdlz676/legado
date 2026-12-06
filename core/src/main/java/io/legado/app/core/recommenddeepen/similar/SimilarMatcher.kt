package io.legado.app.core.recommenddeepen.similar

/**
 * 相似度裁决入口：双侧有标签走加权余弦；任一缺标签降级为作者 + 分类档案匹配。
 *
 * 〔口径〕
 * 1. 标签支路：先 [SimilarVector.normalize] 权重，再算余弦；全 0 权重返 0.0 不除零；
 * 2. 降级支路：作者非空且相等记 0.6，分类非空且相等记 0.3，两项重合叠加为 0.9；
 * 3. 双侧档案字段均无重合 → 分数 0.0，标 [SimilarMark.NO_SIGNAL]；
 * 4. 作者 / 分类比对前做空白修剪；空白字段不参与相等判定，避免「双空误判相等」；
 * 5. 纯函数：同一对候选两次裁决逐字段一致；不联网、不读时钟、不持随机源。
 */
object SimilarMatcher {

    /** 作者重合贡献分；高于分类，因作者区分度更强。 */
    private const val AUTHOR_SCORE: Double = 0.6

    /** 分类重合贡献分；低于作者，分类粒度粗、重合噪声大。 */
    private const val CATEGORY_SCORE: Double = 0.3

    /** 作者 + 分类双侧重合时的叠加分；封顶 0.9，留出完全一致标签的上限空间。 */
    private const val BOTH_PROFILE_SCORE: Double = 0.9

    /**
     * 比对一对候选。
     *
     * @param a 左侧候选
     * @param b 右侧候选
     * @return 相似度回执；分数恒 [0,1]，支路见 [SimilarOutcome.mark]
     */
    fun compare(a: SimilarItem, b: SimilarItem): SimilarOutcome {
        if (a.hasTags() && b.hasTags()) {
            val va = SimilarVector.normalize(a.tagWeights)
            val vb = SimilarVector.normalize(b.tagWeights)
            val score = SimilarVector.cosine(va, vb)
            val shared = SimilarVector.sharedKeyCount(va, vb)
            val note = if (shared == 0) "标签无交集，余弦 0.0" else "标签加权余弦，共享 $shared 个标签"
            return SimilarOutcome(
                a = a.id,
                b = b.id,
                score = score,
                mark = SimilarMark.TAG_COSINE,
                sharedTags = shared,
                note = note,
            )
        }

        // 降级支路：至少一侧缺标签，档案字段逐字段比对。
        val authorHit = fieldEquals(a.author, b.author)
        val categoryHit = fieldEquals(a.category, b.category)
        val score = when {
            authorHit && categoryHit -> BOTH_PROFILE_SCORE
            authorHit -> AUTHOR_SCORE
            categoryHit -> CATEGORY_SCORE
            else -> 0.0
        }
        val mark = if (score <= 0.0) SimilarMark.NO_SIGNAL else SimilarMark.FALLBACK_PROFILE
        val missingSide = when {
            !a.hasTags() && !b.hasTags() -> "双侧均缺标签"
            !a.hasTags() -> "左侧缺标签"
            else -> "右侧缺标签"
        }
        val note = buildString {
            append(missingSide).append("，档案匹配")
            if (authorHit) append("；作者重合")
            if (categoryHit) append("；分类重合")
            if (!authorHit && !categoryHit) append("；作者分类均无重合")
        }
        return SimilarOutcome(
            a = a.id,
            b = b.id,
            score = score,
            mark = mark,
            sharedTags = 0,
            note = note,
        )
    }

    /**
     * 档案字段相等判定：双侧修剪后非空且相等才命中；任一空白视为缺失，不判重合。
     *
     * 为什么双空不算相等：两本资料都没填作者不构成相似证据，误判会把冷启动
     * 空资料候选堆到一起，违背降级兜底的初衷。
     */
    private fun fieldEquals(left: String, right: String): Boolean {
        val l = left.trim()
        val r = right.trim()
        return l.isNotEmpty() && r.isNotEmpty() && l == r
    }
}
