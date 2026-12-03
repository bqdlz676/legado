package io.legado.app.core.text.layout.hyphen

/**
 * 整词下沉兜底：没有任何合法断点时，按可用宽决定原词放下还是整词推到下一行。
 *
 * 〔口径〕超宽时返空串标 [Result.SINK]：不硬切、不截断成省略号，宁可留一段空白
 * 也不把词义切断。可用宽 ≤0 判 [Result.INVALID]。
 */
object Fallback {

    /** 兜底结果：[FITS] 原词可放下；[SINK] 整词下沉；[INVALID] 可用宽非法。 */
    enum class Result { FITS, SINK, INVALID }

    /** 兜底结果载体：[word] 放下时为原词，下沉时为空串。 */
    data class Outcome(val word: String, val status: Result)

    /**
     * 判定整词是否放得下。
     *
     * @param availWidthPx 本行剩余可用宽（px）；[charWidthPx] 单字母身宽（px）。
     * @param spec 断点规格预留：整词下沉不看两侧下限，供上层回灌同一口径。
     */
    fun fallback(
        word: String,
        availWidthPx: Double,
        charWidthPx: Double,
        spec: Rule.Spec = Rule.Spec(),
    ): Outcome {
        if (availWidthPx <= 0.0) return Outcome(word, Result.INVALID)
        val fullWidth = word.length * charWidthPx
        return if (availWidthPx >= fullWidth) Outcome(word, Result.FITS)
        else Outcome("", Result.SINK)
    }
}
