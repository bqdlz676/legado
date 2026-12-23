package io.legado.app.core.text.layout.blend

/**
 * 图层链合成统计：层数、空层跳过数、各模式使用次数、五类标记次数、平均亮度与通道极值。
 *
 * 〔口径〕平均亮度 = 输出三通道算术均值 / 255.0（黑 0、白 1），不做 sRGB 反伽马；
 * 最暗 / 最亮通道取输出 RGB 三值；空链亮度返 null，不拿空除。本件为只读快照：
 * 模式表拷贝封存，外部回写快照不影响合成结果。
 */
data class BlendStats(
    val layerCount: Int,
    val appliedCount: Int,
    val skippedEmpty: Int,
    val modeUsage: Map<BlendMode, Int>,
    val invalid: Int,
    val clamped: Int,
    val transparent: Int,
    val opaque: Int,
    val overCap: Int,
    val averageLuminance: Double?,
    val darkestChannel: Int,
    val brightestChannel: Int,
) {

    companion object {

        /** 由一次 [Stack.Result] 回算只读统计；空链亮度为 null、极值取 0。 */
        fun summarize(result: Stack.Result): BlendStats {
            val rgb = result.rgb
            // 空链：无图层参与合成，亮度返 null，通道极值记 0，不拿底层色充当合成极值。
            val empty = result.inputCount == 0
            val mean = if (empty || rgb.isEmpty()) null else rgb.average() / 255.0
            return BlendStats(
                layerCount = result.inputCount,
                appliedCount = result.appliedCount,
                skippedEmpty = result.skippedEmpty,
                modeUsage = result.modeUsage.toMap(),
                invalid = result.invalid,
                clamped = result.clamped,
                transparent = result.transparent,
                opaque = result.opaque,
                overCap = if (result.overCap) 1 else 0,
                averageLuminance = mean?.coerceIn(0.0, 1.0),
                darkestChannel = if (empty) 0 else rgb.minOrNull() ?: 0,
                brightestChannel = if (empty) 0 else rgb.maxOrNull() ?: 0,
            )
        }
    }
}
