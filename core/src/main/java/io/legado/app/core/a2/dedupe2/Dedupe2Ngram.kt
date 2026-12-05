package io.legado.app.core.a2.dedupe2

/**
 * 段落去重三态（枚举收敛，不散字符串）。
 *
 * - [ASSUMED]：由 n-gram Jaccard 模型推定的重复 / 唯一段落。
 * - [CLAMPED]：相似度阈值或 n 元阶数越界，已钳制到合法区间，整趟带此标记。
 * - [INVALID]：归一后为空（空白段、纯标点），不参与入簇与相似度比对。
 */
enum class Dedupe2Verdict { ASSUMED, CLAMPED, INVALID }

/**
 * 单段落回执（不可变）。
 *
 * @param index 原始下标（保序）
 * @param text 原文
 * @param verdict 三态
 * @param kept 是否为本簇保留本；非法段恒 false
 * @param clusterId 所属簇下标；未入簇 / 非法为 -1
 */
data class D2Paragraph(
    val index: Int,
    val text: String,
    val verdict: Dedupe2Verdict,
    val kept: Boolean,
    val clusterId: Int,
)

/**
 * 重复簇回执（不可变）。
 *
 * @param clusterId 簇下标
 * @param members 簇内原始下标（升序）
 * @param keptIndex 保留下标：簇内最长者，并列取最早下标（保首保长）
 */
data class D2Cluster(
    val clusterId: Int,
    val members: List<Int>,
    val keptIndex: Int,
)

/**
 * 归一与 n-gram / Jaccard 辅助件（纯函数）。
 *
 * 为什么用字符 n-gram 而不是整串等值：章节广告、作者名、分隔符噪声在整串比对
 * 下会漏判；二元组保留局部邻接关系，对空格 / 标点 / 大小写扰动更稳。
 */
object Dedupe2Ngram {

    /** 归一：去首尾空白、转小写、滤掉非字母数字字符（汉字保留）。 */
    fun normalize(text: String): String =
        text.trim().lowercase().filter { it.isLetterOrDigit() }

    /**
     * 字符 n-gram 集合；归一后短于 n 时退回整串单元素集合，空串返空集。
     * n <=1 按一元组处理；调用方负责把越界 n 钳到 1。
     */
    fun ngrams(text: String, n: Int): Set<String> {
        val norm = normalize(text)
        if (norm.isEmpty()) return emptySet()
        val k = if (n <= 1) 1 else n
        if (norm.length < k) return setOf(norm)
        val out = HashSet<String>()
        for (i in 0..norm.length - k) {
            out.add(norm.substring(i, i + k))
        }
        return out
    }

    /**
     * Jaccard 相似度 0..1：交集 / 并集。
     * 两空集约定 0.0；空段已在上游判 INVALID，不会走到这里参与比对。
     */
    fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 0.0
        val inter = a.intersect(b).size
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union
    }
}
