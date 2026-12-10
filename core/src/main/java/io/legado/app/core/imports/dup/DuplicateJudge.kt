package io.legado.app.core.imports.dup

/**
 * 重复判定器（纯 JVM 纯函数，无状态、不读时钟/随机/日志）。
 *
 * 主路径：标题 + 作者 + 字数三元组近似判重；
 * 降级路径：作者或字数缺任一字段 → 标题 + 首段指纹；
 * 阈值由 [DupThresholds] 注入，可调；结论给 [DupState] 三态与依据。
 */
object DuplicateJudge {

    /**
     * 比对两本书籍指纹。
     *
     * @param a 待判指纹一；@param b 待判指纹二。
     * @param thresholds 判重阈值，缺省 [DupThresholds.default]。
     */
    fun judge(
        a: BookFingerprint,
        b: BookFingerprint,
        thresholds: DupThresholds = DupThresholds.default,
    ): Verdict {
        // 边界：标题空白的记录无法定位，直接新增，不参与判重，也不抛异常。
        if (a.title.isBlank() || b.title.isBlank()) {
            return Verdict(
                state = DupState.NEW,
                score = 0.0,
                basis = "标题空白，不可判重，按新增处理",
                notes = listOf("blank-title"),
            )
        }

        val titleScore = jaccard(normalize(a.title), normalize(b.title))
        val authorA = a.author?.takeIf { it.isNotBlank() }
        val authorB = b.author?.takeIf { it.isNotBlank() }
        val wcA = a.wordCount
        val wcB = b.wordCount

        // 缺字段判定：作者或字数任一缺失，三元组不成立，走降级路径。
        val degraded = authorA == null || authorB == null || wcA == null || wcB == null

        if (!degraded) {
            val authorScore = jaccard(normalize(authorA!!), normalize(authorB!!))
            val wcRatio = wordCountRatio(wcA!!, wcB!!)
            val hitTitle = titleScore >= thresholds.titleMin
            val hitAuthor = authorScore >= thresholds.authorMin
            val hitWc = wcRatio <= thresholds.wordCountRatio
            val score = (titleScore + authorScore + (1.0 - wcRatio)) / 3.0
            return when {
                // 三元组全部命中：判重复，可合并。
                hitTitle && hitAuthor && hitWc -> Verdict(
                    state = DupState.DUPLICATE,
                    score = score,
                    basis = "标题+作者+字数三元组全部命中，判重复",
                    notes = listOf("triple-title", "triple-author", "triple-wc"),
                )
                // 标题、作者相符但字数悬殊：灰区，疑似待复核；作者不符但标题+字数相符，同落疑似。
                hitTitle && hitAuthor && !hitWc -> Verdict(
                    state = DupState.SUSPECT,
                    score = score,
                    basis = "标题+作者相符，字数不符，疑似同书",
                    notes = listOf("suspect-partial"),
                )
                hitTitle && hitWc && !hitAuthor -> Verdict(
                    state = DupState.SUSPECT,
                    score = score,
                    basis = "标题+字数相符，作者不符，疑似同书",
                    notes = listOf("suspect-partial"),
                )
                // 三元组未能同时命中：新增。
                else -> Verdict(
                    state = DupState.NEW,
                    score = score,
                    basis = "三元组未能同时命中，判新增",
                    notes = listOf("triple-miss"),
                )
            }
        }

        // 降级路径：缺作者或缺字数 → 标题 + 首段指纹；首段摘要不等即视为首段不符。
        val paraScore = paragraphScore(a, b)
        val hitTitle = titleScore >= thresholds.titleMin
        val hitPara = paraScore >= thresholds.fingerprintMin
        val score = (titleScore + paraScore) / 2.0
        return when {
            hitTitle && hitPara -> Verdict(
                state = DupState.DUPLICATE,
                score = score,
                basis = "字段缺失降级：标题+首段指纹命中，判重复",
                notes = listOf("degraded", "fingerprint"),
            )
            hitTitle || hitPara -> Verdict(
                state = DupState.SUSPECT,
                score = score,
                basis = "字段缺失降级：仅标题或首段一项相符，疑似同书",
                notes = listOf("degraded", "suspect-partial"),
            )
            else -> Verdict(
                state = DupState.NEW,
                score = score,
                basis = "降级路径标题与首段均未命中，判新增",
                notes = listOf("degraded", "miss"),
            )
        }
    }

    // --- 私有纯函数：归一 / 相似度，均不依赖平台类型 ---

    /** 标题/作者归一：去空白、小写、压折叠空格、剥常用标点；为什么——标点与空格差异不应拉低相似度。 */
    private fun normalize(s: String): String = s.trim().lowercase()
        .replace(Regex("\\s+"), " ")
        .replace(Regex("[\\p{Punct}，。！？、；：“”‘’《》（）…—-]"), "")

    /** 字符集 Jaccard 相似度：标题/作者的轻量近似比对，不引外部分词库。 */
    private fun jaccard(x: String, y: String): Double {
        if (x.isEmpty() && y.isEmpty()) return 1.0
        if (x.isEmpty() || y.isEmpty()) return 0.0
        val sx = x.toSet()
        val sy = y.toSet()
        val inter = (sx intersect sy).size
        val union = (sx union sy).size
        return if (union == 0) 0.0 else inter.toDouble() / union.toDouble()
    }

    /** 字数差异比：|差|/max(字数)；双零视为相符，避免除零。 */
    private fun wordCountRatio(a: Long, b: Long): Double {
        val max = if (a > b) a else b
        if (max == 0L) return 0.0
        val diff = if (a > b) a - b else b - a
        return diff.toDouble() / max.toDouble()
    }

    /** 首段相似度：摘要相等给 1，不等给 0；任一缺首段给 0（缺首段不构成相符依据）。 */
    private fun paragraphScore(a: BookFingerprint, b: BookFingerprint): Double {
        if (a.paragraphDigest.isEmpty() || b.paragraphDigest.isEmpty()) return 0.0
        return if (a.paragraphDigest == b.paragraphDigest) 1.0 else 0.0
    }
}
