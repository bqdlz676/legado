package io.legado.app.core.a2.pinyin2

/**
 * 拼音转换画像只读快照。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param convertCount 整串转换上报轮次
 * @param polyphoneCount 命中多音字的字数（按字计）
 * @param unmappedCount 表外汉字原样回落的字数
 * @param invalidCount 音节组合校验判非法的次数
 * @param clampedCount 声调越界被钳制的次数
 * @param totalChars 累计参与转换的字符数（摊平均数的分母）
 * @param totalSyllables 累计落到音节的字数（摊平均数的分子）
 * @param avgSyllablesPerChar 平均每字音节数；零记录返回 0
 */
data class PinyinStats(
    val convertCount: Long,
    val polyphoneCount: Long,
    val unmappedCount: Long,
    val invalidCount: Long,
    val clampedCount: Long,
    val totalChars: Long,
    val totalSyllables: Long,
    val avgSyllablesPerChar: Double,
) {
    companion object {
        /** 空基线：计数归零、均值为 0，避免下游对 null 快照拆字段。 */
        val Empty: PinyinStats = PinyinStats(0, 0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：转换支路、音节校验支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：整串转换来自转换器回执，invalid/clamped 来自音节校验器
 * 回执，两路在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class PinyinStatsRecorder {

    private var convertCount = 0L
    private var polyphoneCount = 0L
    private var unmappedCount = 0L
    private var invalidCount = 0L
    private var clampedCount = 0L
    private var totalChars = 0L
    private var totalSyllables = 0L

    /** 上报一轮整串转换：计轮次、多音字、表外字与音节摊算口径。 */
    fun recordConvert(result: ConvertResult) {
        convertCount++
        totalChars += result.charCount.toLong()
        totalSyllables += result.syllableCount.toLong()
        result.entries.forEach { entry ->
            if (entry.polyphone) polyphoneCount++
            if (entry.unmapped) unmappedCount++
        }
    }

    /** 上报一次音节校验：仅回执标 invalid / clamped 时分别计入。 */
    fun recordSyllable(outcome: SyllableOutcome) {
        if (outcome.invalid) invalidCount++
        if (outcome.clamped) clampedCount++
    }

    /** 取当前计数只读快照；分母为 0 时均值返 0，不做除零。 */
    fun snapshot(): PinyinStats {
        val avg = if (totalChars == 0L) 0.0 else totalSyllables.toDouble() / totalChars
        return PinyinStats(
            convertCount = convertCount,
            polyphoneCount = polyphoneCount,
            unmappedCount = unmappedCount,
            invalidCount = invalidCount,
            clampedCount = clampedCount,
            totalChars = totalChars,
            totalSyllables = totalSyllables,
            avgSyllablesPerChar = avg,
        )
    }
}
