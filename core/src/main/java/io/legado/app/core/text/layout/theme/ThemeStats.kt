package io.legado.app.core.text.layout.theme

/** 一条待校验配色：类目名 + 实测对比度（比值，写实数值不写百分比）。 */
data class ContrastItem(val label: String, val ratio: Double)

/**
 * 主题度量汇总：六级字号 / 行高快照、最低对比度项、越界钳制次数。
 *
 * 〔口径〕最低项取比值最小的一条；空表记 null，不拿默认值凑数。统计只读输入快照，不回写阶表。
 */
data class ThemeStats(
    val steps: List<ScaleStep>,
    val lowest: ContrastItem?,
    val clampedCount: Int,
) {

    companion object {
        /** 汇总一份阶表与一组配色项：阶表取全量六级，clamped 次数逐阶计数。 */
        fun summarize(scale: TypographyScale, items: List<ContrastItem>): ThemeStats =
            build(steps = scale.all(), items = items)

        /** 按显式阶列表汇总：越界钳制的阶由调用方经 [TypographyScale.step] 带入，计数不改写。 */
        fun build(steps: List<ScaleStep>, items: List<ContrastItem>): ThemeStats =
            ThemeStats(
                steps = steps,
                lowest = items.minByOrNull { it.ratio },
                clampedCount = steps.count { it.clamped },
            )
    }
}
