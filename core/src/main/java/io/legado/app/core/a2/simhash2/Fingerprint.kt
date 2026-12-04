package io.legado.app.core.a2.simhash2

/**
 * 文本指纹结果快照。
 *
 * @param fingerprint 64 位 simhash 指纹；空输入约定为 0L
 * @param emptyInput 无任何有效分词（空串、纯空白、单字未成二元组）时置 true，
 *  为什么单独留标：指纹 0 在合法文本里也可能恰好出现，不能拿指纹值反推空输入，
 *  空集口径必须由状态位显式给出。
 */
data class FingerprintResult(
    val fingerprint: Long,
    val emptyInput: Boolean,
)

/**
 * 64 位 simhash 指纹器。
 *
 * 分词口径：中文连续段切相邻二元组（bigram）；英文连续段收成一个小写单词；
 * 数字、标点、空白不作分词。为什么选二元组而不是单字：单字区分度太低，两篇
 * 同题材文本字频接近就会撞指纹；二元组保留了局部邻接关系，对调序与个别字
 * 改动更稳。
 *
 * 为什么自实现 FNV-1a 哈希而不引外部库：本层约束只允许 kotlin.math 标准依赖，
 * FNV 是确定性散列，同词同哈希在 JVM 各版本一致，可回归、可对账。
 */
object Fingerprinter {

    /** 分词入口暴露给测试与上层复核；返回顺序为原文先后。 */
    fun tokenize(text: String): List<String> {
        val tokens = mutableListOf<String>()
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            when {
                isCjk(ch) -> {
                    val run = StringBuilder()
                    while (i < n && isCjk(text[i])) {
                        run.append(text[i])
                        i += 1
                    }
                    for (j in 0 until run.length - 1) {
                        tokens.add(run.substring(j, j + 2))
                    }
                }

                isAsciiLetter(ch) -> {
                    val run = StringBuilder()
                    while (i < n && isAsciiLetter(text[i])) {
                        run.append(text[i])
                        i += 1
                    }
                    tokens.add(run.toString().lowercase())
                }

                else -> i += 1
            }
        }
        return tokens
    }

    /**
     * 计算文本指纹。
     *
     * 算法：每个分词按频次加权；64 个比特位各累加正频次（位为 1）与负频次（位为 0），
     * 累加值为正的位置 1，其余位置 0。频次权重让高频分词对指纹的影响大于低频分词。
     */
    fun fingerprint(text: String): FingerprintResult {
        val tokens = tokenize(text)
        if (tokens.isEmpty()) {
            return FingerprintResult(fingerprint = 0L, emptyInput = true)
        }
        val frequency = tokens.groupingBy { it }.eachCount()
        val bitWeight = LongArray(64)
        for ((token, freq) in frequency) {
            val hash = hash64(token)
            for (bit in 0 until 64) {
                val bitOn = ((hash ushr bit) and 1L) == 1L
                bitWeight[bit] += if (bitOn) freq.toLong() else -freq.toLong()
            }
        }
        var fp = 0L
        for (bit in 0 until 64) {
            if (bitWeight[bit] > 0) fp = fp or (1L shl bit)
        }
        return FingerprintResult(fingerprint = fp, emptyInput = false)
    }

    /** FNV-1a 64 位散列：偏移基值与素数取标准常量，逐字符异或再乘素数。 */
    private fun hash64(token: String): Long {
        var hash = -3750763034362895579L
        for (ch in token) {
            hash = hash xor ch.code.toLong()
            hash *= 1099511628211L
        }
        return hash
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }

    private fun isAsciiLetter(ch: Char): Boolean = ch.code in 0x41..0x5A || ch.code in 0x61..0x7A
}
