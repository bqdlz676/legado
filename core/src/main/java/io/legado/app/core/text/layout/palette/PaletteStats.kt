package io.legado.app.core.text.layout.palette

/**
 * 配色链路运行统计：clamped / empty / neutral / exhausted 次数、提取色数、平均与最低对比度。
 *
 * 〔记账口径〕四类标记按来源分别入账；对比度样本来自每次修正复核结果，平均为算术均值，
 * 最低为样本最小值；无样本时平均 / 最低为 null。对外只暴露只读快照，调试回执不得就地改计数。
 */
class PaletteStats {

    private var _clamped = 0
    private var _empty = 0
    private var _neutral = 0
    private var _exhausted = 0
    private var _extractedColors = 0
    private val ratios = mutableListOf<Double>()

    /** 记录一次主色提取：[empty] 空样本、[clamped] 桶数非法、[extracted] 入库样本色数。 */
    fun recordDominant(empty: Boolean, clamped: Boolean, extracted: Int) {
        if (empty) _empty += 1
        if (clamped) _clamped += 1
        if (extracted > 0) _extractedColors += extracted
    }

    /** 记录一次派生：[neutral] 为真累加中性回落次数。 */
    fun recordDerive(neutral: Boolean) {
        if (neutral) _neutral += 1
    }

    /** 记录一次对比度修正：[exhausted] 步进用尽、[clamped] 阈值非法，[ratio] 复核后比值入账。 */
    fun recordFix(exhausted: Boolean, clamped: Boolean, ratio: Double) {
        if (exhausted) _exhausted += 1
        if (clamped) _clamped += 1
        ratios.add(ratio)
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): PaletteStatsSnapshot {
        val average = if (ratios.isEmpty()) null else ratios.average()
        val minimum = if (ratios.isEmpty()) null else ratios.minOrNull()
        return PaletteStatsSnapshot(
            clampedCount = _clamped,
            emptyCount = _empty,
            neutralCount = _neutral,
            exhaustedCount = _exhausted,
            extractedColorCount = _extractedColors,
            averageRatio = average,
            minRatio = minimum,
        )
    }
}

/**
 * 只读统计快照。
 *
 * @property clampedCount 参数越界被钳制的次数。
 * @property emptyCount 空样本提取次数。
 * @property neutralCount 低饱和退回中性灰系次数。
 * @property exhaustedCount 对比度步进用尽次数。
 * @property extractedColorCount 累计入库样本色数。
 * @property averageRatio 已记录对比度样本均值；无样本为 null。
 * @property minRatio 已记录对比度样本最小值；无样本为 null。
 */
data class PaletteStatsSnapshot(
    val clampedCount: Int,
    val emptyCount: Int,
    val neutralCount: Int,
    val exhaustedCount: Int,
    val extractedColorCount: Int,
    val averageRatio: Double?,
    val minRatio: Double?,
)
