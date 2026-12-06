package io.legado.app.core.stats.exporttext.cell

/**
 * 百分比：0..1 比率转一位小数百分号串；越界钳到 0..100。
 *
 * 为什么钳而不是报错——统计报表上层可能传入进度回退、采样失真的比率，
 * 越界在展示层兜住，避免整份导出被一行脏数据打崩；负零经 [CellNumber] 归一。
 */
object CellPercent {

    /**
     * 比率 → "xx.x%" 串。
     * @param ratio 进度比率；<0 记 0.0%，>1 记 100.0%。
     */
    fun of(ratio: Double): String {
        val clamped = ratio.coerceIn(0.0, 1.0)
        return CellNumber.fixed(clamped * 100.0, 1) + "%"
    }
}
