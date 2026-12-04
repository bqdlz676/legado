package io.legado.app.core.text.layout.sentbreak

/**
 * 过短句合并结果：合并后的句序列、被并入句数、拒绝合并次数、是否回落不限。
 */
data class MergeResult(
    val sentences: List<Sentence>,
    val mergedIntoCount: Int,
    val refusedCount: Int,
    val invalid: Boolean,
)

/**
 * 短句归并：避免一句只剩「好。」这类碎片句。
 *
 * 口径：
 * - 单句字符数低于 [minChars]（默认 [DEFAULT_MIN_CHARS]）时，先与上一句合并，
 *   上一句不存在或合不进时再与下一句合并；合并后的句标 [SentenceFlag.SHORT_MERGED]。
 * - 合并后超过 [maxChars] 判 `refused`：宁可保留短句，不切出超长句；该句标
 *   [SentenceFlag.REFUSED]，不计入被并入句数。
 * - [maxChars] ≤ 0 判 `invalid`，回落不限长，原句序列原样返回。
 */
object Merge {

    /** 可注入下限：句长低于此值才触发归并。 */
    const val DEFAULT_MIN_CHARS: Int = 4

    fun merge(
        sentences: List<Sentence>,
        maxChars: Int,
        minChars: Int = DEFAULT_MIN_CHARS,
    ): MergeResult {
        if (maxChars <= 0) {
            return MergeResult(sentences, mergedIntoCount = 0, refusedCount = 0, invalid = true)
        }

        val out = mutableListOf<Sentence>()
        var mergedInto = 0
        var refused = 0
        var i = 0

        while (i < sentences.size) {
            val current = sentences[i]

            if (current.length >= minChars) {
                out.add(current)
                i++
                continue
            }

            val previous = out.lastOrNull()
            if (previous != null) {
                val combined = previous.text + current.text
                if (combined.length <= maxChars) {
                    out[out.lastIndex] = previous.copy(
                        end = current.end,
                        text = combined,
                        flags = previous.flags + SentenceFlag.SHORT_MERGED,
                    )
                    mergedInto++
                    i++
                    continue
                }
            }

            val next = sentences.getOrNull(i + 1)
            if (next != null) {
                val combined = current.text + next.text
                if (combined.length <= maxChars) {
                    out.add(
                        current.copy(
                            end = next.end,
                            text = combined,
                            flags = current.flags + SentenceFlag.SHORT_MERGED,
                        ),
                    )
                    mergedInto++
                    i += 2
                    continue
                }
            }

            out.add(current.copy(flags = current.flags + SentenceFlag.REFUSED))
            refused++
            i++
        }

        return MergeResult(out, mergedIntoCount = mergedInto, refusedCount = refused, invalid = false)
    }
}
