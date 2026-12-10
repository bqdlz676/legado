package io.legado.app.core.host.doutext

/**
 * 断句宿主：把一段古文按句末标点切成句子，保留原文偏移。
 * 为什么不用 split：split 会丢偏移，也会把连续标点切出空串；断句需要偏移与空串过滤同时成立。
 * 适用条件：入参是内存字符串，不做 IO，不依赖语言模型。
 */
class DoutextHost {

    /**
     * 断句入口：先拦空串与超长文本，再沿句末标点逐句切分，连续标点并入同一句尾、纯标点片段丢弃。
     * 每句保留原文半开区间偏移，末句无标点用空格占位而不伪造终止符，断句结果可回跳原文定位。
     */
    fun split(text: String): DoutextResult {
        if (text.isEmpty()) {
            return DoutextResult.Empty(KEY_EMPTY)
        }
        if (text.length > MAX_CHARS) {
            return DoutextResult.Failed(CODE_TOO_LONG, KEY_TOO_LONG)
        }
        val sentences = mutableListOf<DoutextSentence>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (DoutextTerminators.isTerminator(c)) {
                // 连续标点归入同一句尾，避免切出空句；句尾标点取最后一个。
                var j = i
                while (j + 1 < text.length && DoutextTerminators.isTerminator(text[j + 1])) j += 1
                val piece = text.substring(start, j + 1).trim()
                if (piece.isNotEmpty() && !isAllTerminators(piece)) {
                    sentences.add(DoutextSentence(start, j + 1, piece, text[j]))
                }
                start = j + 1
                i = j + 1
            } else {
                i += 1
            }
        }
        if (start < text.length) {
            val tail = text.substring(start).trim()
            if (tail.isNotEmpty()) {
                // 末句没有句末标点属正常（段落未完），终止符给空格占位，不伪造标点。
                sentences.add(DoutextSentence(start, text.length, tail, ' '))
            }
        }
        if (sentences.isEmpty()) {
            return DoutextResult.Empty(KEY_NO_SENTENCE)
        }
        if (sentences.size > MAX_SENTENCES) {
            val kept = sentences.subList(0, MAX_SENTENCES).toList()
            return DoutextResult.Degraded(kept, sentences.size - MAX_SENTENCES)
        }
        var longest = 0
        for (idx in sentences.indices) {
            if (sentences[idx].end - sentences[idx].start >
                sentences[longest].end - sentences[longest].start
            ) {
                longest = idx
            }
        }
        return DoutextResult.Ready(sentences, text.length, longest)
    }

    /** 句数，供分页与统计用；非法结果一律 0，不抛异常。 */
    fun count(result: DoutextResult): Int = when (result) {
        is DoutextResult.Ready -> result.sentences.size
        is DoutextResult.Degraded -> result.sentences.size
        else -> 0
    }

    /** 纯标点片段不算句子：古文里连续句号常见，切出来是噪声。 */
    private fun isAllTerminators(piece: String): Boolean {
        for (c in piece) {
            if (!DoutextTerminators.isTerminator(c)) return false
        }
        return true
    }

    /** 取最长句文本，用于"本段最长一句"提示；无句给空串。 */
    fun longestText(result: DoutextResult): String = when (result) {
        is DoutextResult.Ready -> {
            if (result.sentences.isEmpty()) "" else result.sentences[result.longestIndex].text
        }

        is DoutextResult.Degraded -> result.sentences.firstOrNull()?.text ?: ""
        else -> ""
    }

    /** 估算朗读总时长（毫秒）：中文按每字 minMsPerChar 计，标点额外停顿；缺省走 DEFAULT_MS_PER_CHAR。 */
    fun estimateMs(result: DoutextResult, minMsPerChar: Int = DEFAULT_MS_PER_CHAR): Long {
        if (minMsPerChar <= 0) return 0L
        return when (result) {
            is DoutextResult.Ready -> {
                var total = 0L
                for (s in result.sentences) {
                    total += (s.end - s.start).toLong() * minMsPerChar
                }
                total
            }

            else -> 0L
        }
    }

    companion object {
        const val MAX_CHARS = 20000
        const val DEFAULT_MS_PER_CHAR = 180
        const val MAX_SENTENCES = 800
        const val CODE_TOO_LONG = 1
        const val KEY_EMPTY = "dou.text.empty"
        const val KEY_NO_SENTENCE = "dou.text.no_sentence"
        const val KEY_TOO_LONG = "dou.text.too_long"
    }
}
