package io.legado.app.core.a2.ngram2

import kotlin.math.exp
import kotlin.math.ln

/**
 * n-gram 统计内核：元组计数、加一（Laplace）平滑、困惑度、词表裁剪。
 *
 * 为什么只做纯计算：本内核服务上层检索 / 推荐的离线统计口径，不读文件、不持线程、
 * 不维护可变全局；入参不可变，出参为只读回执。平滑口径集中在本件，调用方不自行
 * 拼概率公式，避免同一套语料在不同入口算出不同困惑度。
 *
 * 阶数口径：unigram 上下文为空表；bigram 上下文为前一个 token。加一平滑概率
 * P(w|h) = (c(h,w)+1) / (c(h,*)+V)，V 为词表大小；未见元组也有 1/(c(h,*)+V) 的
 * 兜底概率，不会出现 0 概率把困惑度打成无穷大。
 */
object NgramModel2 {

    /** 阶数上限：高于此值钳到本值，避免调用方误传超大阶数撑爆滑动窗口。 */
    const val MAX_ORDER: Int = 5

    /**
     * 文本切词：小写化后按非字母 / 非数字 / 非汉字的连续片段切开，丢弃空段。
     *
     * 为什么不接分词器：core 层零外部依赖，本件只给字符级 / 空白级可比对 token；
     * 中文按字入流，英文按词入流，混排时各自落位。
     */
    fun tokenize(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val tokens = ArrayList<String>()
        val current = StringBuilder()
        for (ch in text.lowercase()) {
            if (ch.isLetterOrDigit() || ch in '\u4e00'..'\u9fff') {
                current.append(ch)
            } else if (current.isNotEmpty()) {
                tokens.add(current.toString())
                current.clear()
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens
    }

    /**
     * 统计 token 流的 n-gram 元组计数。
     *
     * @param tokens 已切分 token 序列
     * @param order 元组阶数；<1 判 INVALID，> [MAX_ORDER] 钳到上限并标 CLAMPED
     * @return 计数回执；token 数少于阶数时标 ASSUMED，元组表为空
     */
    fun count(tokens: List<String>, order: Int): NgramOutcome {
        if (tokens.isEmpty()) {
            return NgramOutcome(emptyList(), order, NgramMark2.INVALID, emptyList(), emptySet())
        }
        if (order < 1) {
            return NgramOutcome(tokens, order, NgramMark2.INVALID, emptyList(), emptySet())
        }

        var effectiveOrder = order
        var mark = NgramMark2.PLAIN
        if (order > MAX_ORDER) {
            effectiveOrder = MAX_ORDER
            mark = NgramMark2.CLAMPED
        }
        if (tokens.size < effectiveOrder) {
            return NgramOutcome(tokens, effectiveOrder, NgramMark2.ASSUMED, emptyList(), tokens.toSet())
        }

        val raw = HashMap<List<String>, Int>()
        for (i in 0..tokens.size - effectiveOrder) {
            val gram = tokens.subList(i, i + effectiveOrder)
            raw[gram] = (raw[gram] ?: 0) + 1
        }
        val grams = raw.entries
            .map { NgramCount(it.key, it.value) }
            .sortedWith(compareByDescending<NgramCount> { it.count }.thenBy { it.gram.joinToString(" ") })
        return NgramOutcome(tokens, effectiveOrder, mark, grams, tokens.toSet())
    }

    /**
     * 加一平滑条件概率 P(w | context)。
     *
     * @param context 上下文 token 序列；unigram 传空表
     * @param word 待估词
     * @param gramCounts 元组计数表（键为完整元组）
     * @param contextTotals 上下文计数表（键为上下文序列，值为该上下文出现总次数）
     * @param vocabSize 词表大小 V；<=0 时概率兜底 0.0，不除零
     */
    fun addOneProbability(
        context: List<String>,
        word: String,
        gramCounts: Map<List<String>, Int>,
        contextTotals: Map<List<String>, Int>,
        vocabSize: Int,
    ): Double {
        if (vocabSize <= 0) return 0.0
        val numerator = (gramCounts[context + word] ?: 0) + 1
        val denominator = (contextTotals[context] ?: 0) + vocabSize
        return numerator.toDouble() / denominator
    }

    /**
     * 困惑度：PP = exp( -(1/N) Σ log P(w_i | context_i) )。
     *
     * 序列短于阶数、词表为空或阶数非法时返回 0.0 兜底，不抛异常、不返回无穷大；
     * 上层可据回执三态区分「模型可用」与「样本不足」。
     *
     * @param sequence 待评估 token 序列
     * @param gramCounts 训练元组计数表
     * @param contextTotals 训练上下文计数表
     * @param vocabSize 词表大小
     * @param order 元组阶数；<1 兜底 0.0
     */
    fun perplexity(
        sequence: List<String>,
        gramCounts: Map<List<String>, Int>,
        contextTotals: Map<List<String>, Int>,
        vocabSize: Int,
        order: Int,
    ): Double {
        if (order < 1 || sequence.size < order || vocabSize <= 0) return 0.0
        val windows = sequence.size - order + 1
        if (windows <= 0) return 0.0
        var nll = 0.0
        for (i in order - 1..sequence.lastIndex) {
            val context = sequence.subList(i - order + 1, i)
            val word = sequence[i]
            val p = addOneProbability(context, word, gramCounts, contextTotals, vocabSize)
            val safeP = if (p <= 0.0) 1e-12 else p
            nll += -ln(safeP)
        }
        return exp(nll / windows)
    }

    /**
     * 词表裁剪：先丢次数低于门槛的词，再按次数降序、词升序保留前 [maxSize] 个。
     *
     * @param counts 词 → 次数
     * @param minCount 保留所需最低次数；<0 钳到 0 并标 CLAMPED
     * @param maxSize 保留容量；<=0 钳到 0 并标 CLAMPED
     */
    fun pruneVocab(counts: Map<String, Int>, minCount: Int, maxSize: Int): PruneResult {
        if (counts.isEmpty()) {
            return PruneResult(emptyList(), 0, NgramMark2.INVALID)
        }
        var floor = minCount
        var cap = maxSize
        var mark = NgramMark2.PLAIN
        if (floor < 0) {
            floor = 0
            mark = NgramMark2.CLAMPED
        }
        if (cap <= 0) {
            cap = 0
            mark = NgramMark2.CLAMPED
        }
        val eligible = counts.entries
            .filter { it.value >= floor }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        val kept = eligible.take(cap).map { it.key }
        return PruneResult(kept, counts.size - kept.size, mark)
    }
}
