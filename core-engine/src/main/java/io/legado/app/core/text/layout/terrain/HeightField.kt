package io.legado.app.core.text.layout.terrain

/**
 * 单点高程采样结果。
 *
 * @property height 高程（米）；[missing] 为 true 时原格点是缺失值，本次高程为平面兜底值 0。
 * @property missing 原格点命中 [HeightField.MISSING] 哨兵，高程已回落 0。
 */
data class HeightSample(val height: Int, val missing: Boolean)

/**
 * 高程场：行优先网格，单位米；供法线、明暗、分档逐格采样。
 *
 * 〔合法性〕cols、rows 非正，或 [heights] 长度不等于 cols×rows，判 [invalid]；
 * 非法场不参与后续采样，调用方须先判 invalid 再取点。
 * 〔接边口径〕越界行列按周期回绕取邻格（c mod cols、r mod rows），
 * 跨瓦片边缘读到的是对侧格，避免接缝处出现断崖。
 * 〔缺失口径〕[MISSING] 哨兵表示无数据（海洋 / 未覆盖）；遇缺失回落 0 并标
 * [HeightSample.missing]，把缺数据当平面处理而不向法线链路抛空。
 */
data class HeightField(
    val cols: Int,
    val rows: Int,
    val cellPx: Int,
    val heights: IntArray,
) {
    /** 尺寸非正或长度与网格不匹配即非法；不向内回填、不截断。 */
    val invalid: Boolean = cols <= 0 || rows <= 0 || heights.size != cols * rows

    /** 周期回绕：负向按数学取模而非向零截断，保证左越界接右缘、上越界接下缘。 */
    private fun wrap(index: Int, bound: Int): Int = ((index % bound) + bound) % bound

    /** 采样 (c, r)；越界接边回绕；格点为缺失值回落 0 并标 missing。非法场返回兜底 0。 */
    fun heightAt(c: Int, r: Int): HeightSample {
        if (invalid) return HeightSample(0, missing = false)
        val cc = wrap(c, cols)
        val rr = wrap(r, rows)
        val h = heights[rr * cols + cc]
        return if (h == MISSING) HeightSample(0, missing = true) else HeightSample(h, missing = false)
    }

    companion object {
        /** 缺失高程哨兵：Int.MIN_VALUE，正常米级高程不可能取到该值。 */
        const val MISSING: Int = Int.MIN_VALUE
    }
}
