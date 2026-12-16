package io.legado.app.core.text.layout.plate

/**
 * 界行（栏间竖线）排布：在版框内空宽内等距给出每条界行的横坐标。
 * 本件只落坐标，不画线；竖排把 x 翻成 y 的方位转换归上层，本件不翻。
 *
 * 〔钳制口径〕界行数 <1 钳到 1（零栏 / 负栏无意义，至少留一条基准线）；线宽 ≤0
 * 钳到 1（零宽线在绘制侧被吞）。任一被钳即置 [clamped]，钳后值不回写偏好。
 *
 * 〔拥挤口径〕界行总占宽 = 条数 × 线宽，超过内空宽判 [crowded]：如实报告不裁切——
 * 说明字号与栏数不匹配，上层应降栏数或收字号，本件不替上层做取舍。
 */
object ColumnRule {

    /**
     * 算界行坐标。
     *
     * 〔等距口径〕内空宽均分为 [count] 份，第 i 条界行贴第 i 份左沿：
     * x_i = innerLeft + innerWidth * i / count（i = 0..count−1），相邻间距相等。
     * 版框塌陷时返回空列表，不吐负坐标。
     */
    fun rules(frame: PlateFrame, count: Int, widthPx: Int): ColumnRulesResult {
        val safeCount = count.coerceAtLeast(1)
        val safeWidth = widthPx.coerceAtLeast(1)
        val clamped = count < 1 || widthPx <= 0

        if (frame.collapsed) {
            return ColumnRulesResult(
                rules = emptyList(),
                count = safeCount,
                widthPx = safeWidth,
                clamped = clamped,
                crowded = false,
            )
        }

        val innerWidth = frame.innerWidth
        val interval = innerWidth / safeCount
        val rules = List(safeCount) { i -> frame.innerLeft + interval * i }
        // 乘积先抬 Long 收口：条数 × 线宽在大栏数下会溢 Int，不能让溢出回绕误判不挤。
        val crowded = safeCount.toLong() * safeWidth > innerWidth.toLong()

        return ColumnRulesResult(
            rules = rules,
            count = safeCount,
            widthPx = safeWidth,
            clamped = clamped,
            crowded = crowded,
        )
    }
}

/**
 * 界行排布回执。
 *
 * @property rules 每条界行横坐标（等距，半开区间口径）；版框塌陷时为空。
 * @property count 钳制后界行数（≥1）。
 * @property widthPx 钳制后界行宽（≥1，px）。
 * @property clamped 条数 / 线宽任一被钳制过。
 * @property crowded 界行总占宽超过内空宽（如实报告，不裁切）。
 */
data class ColumnRulesResult(
    val rules: List<Double>,
    val count: Int,
    val widthPx: Int,
    val clamped: Boolean,
    val crowded: Boolean,
)
