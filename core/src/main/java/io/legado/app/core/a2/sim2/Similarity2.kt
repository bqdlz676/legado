package io.legado.app.core.a2.sim2

import kotlin.math.min
import kotlin.math.sqrt

/**
 * 相似度内核：单位 / 加权编辑距离、Jaro、Jaro-Winkler、字符 n-gram 余弦、阈值分级。
 *
 * 为什么只做纯计算：本内核供上层近重复检测与候选排序离线调用，不读文件、不持线程、
 * 不维护可变全局；入参不可变，出参为只读回执。各算法口径集中在本件，调用方不自行
 * 复现距离公式，避免同一对串在不同入口算出不同相似度。
 *
 * 距离口径：编辑距离以「对齐代价」计；Jaro / Jaro-Winkler 为 0.0..1.0 相似度；
 * 余弦以字符 n-gram 向量夹角计。分级带按余弦落入，阈值集中在 [SimThresholds]。
 */
object Similarity2 {

    /**
     * 单位代价 Levenshtein 编辑距离：插入 / 删除 / 替换各计 1。
     */
    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val swap = prev
            prev = cur
            cur = swap
        }
        return prev[b.length]
    }

    /**
     * 加权 Levenshtein 编辑距离。
     *
     * @param ins 插入代价，须 >=1；非法代价返回 -1 哨兵，不抛异常
     * @param del 删除代价，须 >=1
     * @param sub 替换代价，须 >=1
     */
    fun weightedLevenshtein(a: String, b: String, ins: Int = 1, del: Int = 1, sub: Int = 1): Int {
        if (ins < 1 || del < 1 || sub < 1) return -1
        var prev = IntArray(b.length + 1) { it * ins }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i * del
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else sub
                cur[j] = minOf(cur[j - 1] + ins, prev[j] + del, prev[j - 1] + cost)
            }
            val swap = prev
            prev = cur
            cur = swap
        }
        return prev[b.length]
    }

    /**
     * Jaro 相似度：匹配窗口内同序字符的匹配度与换位折半。
     */
    fun jaro(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val matchDistance = (maxOf(a.length, b.length) / 2 - 1).coerceAtLeast(0)
        val matchA = BooleanArray(a.length)
        val matchB = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            val lo = maxOf(0, i - matchDistance)
            val hi = minOf(b.length - 1, i + matchDistance)
            for (j in lo..hi) {
                if (!matchB[j] && a[i] == b[j]) {
                    matchA[i] = true
                    matchB[j] = true
                    matches++
                    break
                }
            }
        }
        if (matches == 0) return 0.0
        var transpositions = 0
        var k = 0
        for (i in a.indices) {
            if (!matchA[i]) continue
            while (!matchB[k]) k++
            if (a[i] != b[k]) transpositions++
            k++
        }
        transpositions /= 2
        val m = matches.toDouble()
        return (m / a.length + m / b.length + (m - transpositions) / m) / 3.0
    }

    /**
     * Jaro-Winkler 相似度：公共前缀按提升系数加权，分数封顶 1.0。
     *
     * @param boost 前缀提升系数，默认 0.1
     * @param maxPrefix 计入前缀的最大长度，默认 4
     */
    fun jaroWinkler(a: String, b: String, boost: Double = 0.1, maxPrefix: Int = 4): Double {
        val j = jaro(a, b)
        val limit = minOf(maxPrefix, a.length, b.length)
        var prefix = 0
        while (prefix < limit && a[prefix] == b[prefix]) prefix++
        val score = j + prefix * boost * (1 - j)
        return minOf(1.0, score)
    }

    /**
     * 字符 n-gram 向量余弦相似度；两串归一化为小写后取字符元组。
     *
     * @param order 元组阶数，默认 2；<1 或串长不足时返回 0.0
     */
    fun ngramCosine(a: String, b: String, order: Int = 2): Double {
        if (a.isEmpty() || b.isEmpty() || order < 1) return 0.0
        val va = charGrams(a.lowercase(), order)
        val vb = charGrams(b.lowercase(), order)
        if (va.isEmpty() || vb.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        va.forEach { (gram, count) -> dot += count.toDouble() * (vb[gram] ?: 0) }
        va.forEach { normA += it.value.toDouble() * it.value }
        vb.forEach { normB += it.value.toDouble() * it.value }
        if (normA == 0.0 || normB == 0.0) return 0.0
        return dot / (sqrt(normA) * sqrt(normB))
    }

    /**
     * 按相似度分数落分级带；负分判 INVALID。
     */
    fun classify(score: Double, thresholds: SimThresholds = SimThresholds()): SimBand2 {
        if (score < 0.0) return SimBand2.INVALID
        if (score == 1.0) return SimBand2.IDENTICAL
        if (score >= thresholds.close) return SimBand2.CLOSE
        if (score >= thresholds.partial) return SimBand2.PARTIAL
        return SimBand2.DISTANT
    }

    /**
     * 一趟综合比对：四算法同算，分级带按余弦落入。
     *
     * 任一输入空白返 INVALID 回执；两侧均短于二元组长度时余弦向量为空，标 ASSUMED
     * 兜底，其余口径仍照常计算。
     */
    fun compare(a: String, b: String): SimOutcome {
        if (a.isBlank() || b.isBlank()) {
            return SimOutcome(a, b, 0, -1, 0.0, 0.0, 0.0, SimBand2.INVALID, SimMark2.INVALID)
        }
        val lev = levenshtein(a, b)
        val weighted = weightedLevenshtein(a, b)
        val j = jaro(a, b)
        val jw = jaroWinkler(a, b)
        val cos = ngramCosine(a, b)
        val band = classify(cos)
        val mark = if (a.length < 2 && b.length < 2) SimMark2.ASSUMED else SimMark2.PLAIN
        return SimOutcome(a, b, lev, weighted, j, jw, cos, band, mark)
    }

    /** 字符 n-gram 计数表；串长不足阶数返空表。 */
    private fun charGrams(s: String, order: Int): Map<String, Int> {
        if (order < 1 || s.length < order) return emptyMap()
        val out = HashMap<String, Int>()
        for (i in 0..s.length - order) {
            val gram = s.substring(i, i + order)
            out[gram] = (out[gram] ?: 0) + 1
        }
        return out
    }
}
