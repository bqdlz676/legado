package io.legado.app.core.a2.rubyx2

/**
 * 注音排版画像只读快照。
 *
 * @param rubyCount 真正带注音的槽位数（plain / gap 不计）
 * @param overflowCount 注音宽过本字列、需收窄的槽位数
 * @param plainCount 排版支路无注音的槽位数
 * @param gapCount 对齐支路缺注音补空的槽位数
 * @param totalRubyWidth 带注音槽位的注音宽度合计（摊平均宽度的分子）
 * @param avgRubyWidth 平均注音宽度；无注音记录时为 0，不做除零
 */
data class RubyStats(
    val rubyCount: Long,
    val overflowCount: Long,
    val plainCount: Long,
    val gapCount: Long,
    val totalRubyWidth: Long,
    val avgRubyWidth: Double,
) {
    companion object {
        /** 空基线：计数归零、均值为 0，避免下游对 null 快照拆字段。 */
        val Empty: RubyStats = RubyStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：排版支路与对齐支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么 plain 与 gap 分开计：plain 是排版时就没有注音来源，gap 是对齐时按列补的
 * 空；两者成因不同，混在一起会分不清是缺数据还是对齐占位，排障时要分别回查。
 */
class RubyStatsRecorder {

    private var rubyCount = 0L
    private var overflowCount = 0L
    private var plainCount = 0L
    private var gapCount = 0L
    private var totalRubyWidth = 0L

    /** 上报一轮排版：按回执分流 overflow / plain，并累计注音宽度。 */
    fun recordLayout(result: RubyLayoutResult) {
        result.rows.forEach { row ->
            if (row.plain) {
                plainCount++
                return@forEach
            }
            rubyCount++
            totalRubyWidth += row.ruby.length.toLong()
            if (row.overflow) overflowCount++
        }
    }

    /** 上报一轮对齐：累计缺注音补空的 gap 位数。 */
    fun recordAlign(aligned: List<AlignedRuby>) {
        gapCount += aligned.count { it.gap }.toLong()
    }

    /** 取当前计数只读快照；分母为 0 时均值返 0，不做除零。 */
    fun snapshot(): RubyStats {
        val avg = if (rubyCount == 0L) 0.0 else totalRubyWidth.toDouble() / rubyCount
        return RubyStats(
            rubyCount = rubyCount,
            overflowCount = overflowCount,
            plainCount = plainCount,
            gapCount = gapCount,
            totalRubyWidth = totalRubyWidth,
            avgRubyWidth = avg,
        )
    }
}
