package io.legado.app.core.a2.theme2

/**
 * 主题画像只读快照：各槽派生次数、assumed/invalid/lowContrast 计数、平均对比度。
 *
 * 为什么用不可变快照：计数在色板装配与复核链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param assumed 缺槽派生条数
 * @param invalid 非法色值回落条数（含色板非法槽与对比度复核非法输入）
 * @param lowContrast 对比度未达门槛条数
 * @param contrastChecked 有效对比度复核条数（非法输入不计入分母）
 * @param averageContrast 有效复核的平均对比度比值；无复核为 0，不除零
 * @param derivedPerSlot 各槽被派生的次数
 */
data class ThemeStats(
    val assumed: Long,
    val invalid: Long,
    val lowContrast: Long,
    val contrastChecked: Long,
    val averageContrast: Double,
    val derivedPerSlot: Map<PaletteSlot, Long>,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: ThemeStats = ThemeStats(0, 0, 0, 0, 0.0, emptyMap())
    }

    /** 达标的复核条数 = 有效复核 − 低对比；非法输入不占达标分母。 */
    val contrastPassed: Long get() = contrastChecked - lowContrast
}

/**
 * 可变累加器：色板装配结果与对比度复核结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，派生判定归 [Palette]、对比度判定归 [Contrast]。
 */
class ThemeStatsRecorder {

    private var assumed = 0L
    private var invalid = 0L
    private var lowContrast = 0L
    private var checked = 0L
    private var ratioSum = 0.0
    private val derivedPerSlot = HashMap<PaletteSlot, Long>()

    /** 上报一次色板装配：累加派生条数、非法条数，并按槽记派生次数。 */
    fun recordPalette(p: Palette) {
        assumed += p.assumedCount
        invalid += p.invalidCount
        for (slot in p.assumedSlots()) {
            derivedPerSlot[slot] = (derivedPerSlot[slot] ?: 0L) + 1L
        }
    }

    /**
     * 上报一次对比度复核。
     * 非法输入只进 invalid 支路，不计入复核分母与平均对比度——脏数据不进画像。
     */
    fun recordContrast(c: ContrastCheck) {
        if (c.invalid) {
            invalid++
            return
        }
        checked++
        ratioSum += c.ratio
        if (c.lowContrast) lowContrast++
    }

    /** 取当前计数只读快照；平均对比度按有效复核条数摊，无复核返 0 不除零。 */
    fun snapshot(): ThemeStats {
        val avg = if (checked == 0L) 0.0 else ratioSum / checked
        return ThemeStats(
            assumed = assumed,
            invalid = invalid,
            lowContrast = lowContrast,
            contrastChecked = checked,
            averageContrast = avg,
            derivedPerSlot = HashMap(derivedPerSlot),
        )
    }
}
