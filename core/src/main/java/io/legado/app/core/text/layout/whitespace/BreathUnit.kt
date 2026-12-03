package io.legado.app.core.text.layout.whitespace

/**
 * 呼吸单元：版心被切成的一段连续行，记录实占行数与当前占位行数。
 *
 * 〔密度口径〕density = contentLines / capacityLines；capacityLines ≤0 判 [invalid]，
 * 密度不再推算，记 0，下游评分与分配一律跳过该单元。
 * 〔钳制口径〕理论密度落在 [0,1] 之外（内容超容量，或内容为负）时钳回 [0,1] 并标 [clamped]；
 * invalid 单元不发 clamped，避免双层标记叠压。
 *
 * @property index 单元在版心内的序位（由上层切版给定，本层不重排）。
 * @property contentLines 文字实占行数；负数按超空处理，密度侧钳到 0。
 * @property capacityLines 当前占位行数；≤0 视为无效单元。
 */
data class BreathUnit(
    val index: Int,
    val contentLines: Int,
    val capacityLines: Int,
) {
    /** 容量不可信：≤0，不参与评分与分配。 */
    val invalid: Boolean = capacityLines <= 0

    /** 钳制前的密度；invalid 记 0，不拿 ≤0 的容量做除数。 */
    val rawDensity: Double = if (invalid) {
        0.0
    } else {
        contentLines.toDouble() / capacityLines.toDouble()
    }

    /** 理论密度是否落在 [0,1] 之外；invalid 不标。 */
    val clamped: Boolean = !invalid && (rawDensity < 0.0 || rawDensity > 1.0)

    /** 钳后密度 0..1；invalid 记 0。 */
    val density: Double = if (invalid) 0.0 else rawDensity.coerceIn(0.0, 1.0)
}
