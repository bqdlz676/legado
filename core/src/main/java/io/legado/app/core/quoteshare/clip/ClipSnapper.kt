package io.legado.app.core.quoteshare.clip

/**
 * 选区吸附：终点向上（句末方向）对齐到最近句末，起点保持不动。
 * 句末位置由调用方传入（sentenceEnds），本对象不做文本分析；边界统一夹紧。
 */
object ClipSnapper {

    fun snap(text: String, start: Int, end: Int, sentenceEnds: List<Int>): ClipRange {
        val length = text.length
        // 边界夹紧：偏移越界归零/截到长度，避免后续切片越界。
        val clampedStart = start.coerceIn(0, length)
        var clampedEnd = end.coerceIn(0, length)
        // 终点向上吸附：在不超过 clampedEnd 的句末里取最大者；找不到则保持原值。
        var best: Int? = null
        for (pos in sentenceEnds) {
            if (pos in 0..clampedEnd) {
                if (best == null || pos > best) best = pos
            }
        }
        if (best != null) clampedEnd = best
        // 吸附后若终点回落到起点之前，回退为起点，保证区间合法非空。
        if (clampedEnd < clampedStart) clampedEnd = clampedStart
        return ClipRange(clampedStart, clampedEnd)
    }
}
