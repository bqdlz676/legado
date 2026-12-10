package io.legado.app.core.a2.dedupe2

/**
 * 一趟去重回执（不可变纯数据）。
 *
 * @param kept 保留段落（含簇内保长本），按下标升序
 * @param dropped 淘汰副本与非法段落，按下标升序
 * @param clusters 重复簇清单；唯一段不成簇
 * @param threshold 本趟实际采用的相似度阈值（越界已钳制）
 * @param verdict 整趟三态
 */
data class Dedupe2Outcome(
    val kept: List<D2Paragraph>,
    val dropped: List<D2Paragraph>,
    val clusters: List<D2Cluster>,
    val threshold: Double,
    val verdict: Dedupe2Verdict,
)

/**
 * 重复段落检测内核：n-gram Jaccard 阈值判定 + 保首保长择优。
 *
 * 纯函数口径：入参不可变表，出参只读回执；无 IO、无线程、无可变全局。
 *
 * 〔流程〕
 * 1. 归一建 n-gram；归一后为空的段落判 [Dedupe2Verdict.INVALID]，不进簇。
 * 2. 贪心入簇：段落依次与已有簇代表段比对，相似度 ≥ 阈值即归该簇；否则自立新簇。
 * 3. 簇内保长：保留最长段，并列取最早下标；其余标 dropped，原文仍在回执里不抹除。
 */
object Dedupe2Detector {

    /** 默认相似度阈值 0.6：二元组重叠六成以上判重复，挡下同题材的偶合撞词。 */
    const val DEFAULT_THRESHOLD: Double = 0.6

    /**
     * 执行去重。
     *
     * @param paragraphs 段落序列（保序）
     * @param threshold Jaccard 阈值；越界 [0,1] 钳制，整趟标 [Dedupe2Verdict.CLAMPED]
     * @param n n-gram 阶数；<1 钳到 1，整趟标 [Dedupe2Verdict.CLAMPED]
     */
    fun detect(
        paragraphs: List<String>,
        threshold: Double = DEFAULT_THRESHOLD,
        n: Int = 2,
    ): Dedupe2Outcome {
        if (paragraphs.isEmpty()) {
            return Dedupe2Outcome(
                kept = emptyList(),
                dropped = emptyList(),
                clusters = emptyList(),
                threshold = DEFAULT_THRESHOLD,
                verdict = Dedupe2Verdict.INVALID,
            )
        }

        var verdict = Dedupe2Verdict.ASSUMED
        val safeThreshold = when {
            threshold < 0.0 -> { verdict = Dedupe2Verdict.CLAMPED; 0.0 }
            threshold > 1.0 -> { verdict = Dedupe2Verdict.CLAMPED; 1.0 }
            else -> threshold
        }
        val safeN = if (n < 1) {
            verdict = Dedupe2Verdict.CLAMPED
            1
        } else {
            n
        }

        val grams = paragraphs.map { Dedupe2Ngram.ngrams(it, safeN) }
        val invalid = BooleanArray(paragraphs.size)
        paragraphs.forEachIndexed { i, p ->
            if (Dedupe2Ngram.normalize(p).isEmpty()) invalid[i] = true
        }

        val repOfCluster = HashMap<Int, Int>()
        val members = HashMap<Int, ArrayList<Int>>()
        val clusterOf = IntArray(paragraphs.size) { -1 }

        paragraphs.forEachIndexed { i, _ ->
            if (invalid[i]) return@forEachIndexed
            var hitCluster = -1
            var bestSim = safeThreshold
            repOfCluster.forEach { (cid, rep) ->
                val sim = Dedupe2Ngram.jaccard(grams[i], grams[rep])
                if (sim >= bestSim) {
                    bestSim = sim
                    hitCluster = cid
                }
            }
            if (hitCluster >= 0) {
                clusterOf[i] = hitCluster
                members.getValue(hitCluster).add(i)
            } else {
                val cid = members.size
                repOfCluster[cid] = i
                members[cid] = arrayListOf(i)
                clusterOf[i] = cid
            }
        }

        val clusters = ArrayList<D2Cluster>()
        members.forEach { (cid, mem) ->
            // maxByOrNull 并列时返回首个最大值，即最早下标：保首保长。
            val keptIndex = mem.maxByOrNull { idx -> paragraphs[idx].trim().length }!!
            clusters.add(D2Cluster(cid, mem.sorted(), keptIndex))
        }

        val kept = ArrayList<D2Paragraph>()
        val dropped = ArrayList<D2Paragraph>()
        clusters.forEach { c ->
            c.members.forEach { idx ->
                if (idx == c.keptIndex) {
                    kept.add(D2Paragraph(idx, paragraphs[idx], Dedupe2Verdict.ASSUMED, true, c.clusterId))
                } else {
                    dropped.add(D2Paragraph(idx, paragraphs[idx], Dedupe2Verdict.ASSUMED, false, c.clusterId))
                }
            }
        }
        invalid.forEachIndexed { i, flag ->
            if (flag) {
                dropped.add(D2Paragraph(i, paragraphs[i], Dedupe2Verdict.INVALID, false, -1))
            }
        }

        kept.sortBy { it.index }
        dropped.sortBy { it.index }
        return Dedupe2Outcome(kept, dropped, clusters, safeThreshold, verdict)
    }
}
