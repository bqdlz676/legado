package io.legado.app.core.text.layout.spread

/**
 * 拖拽页角坐标：页面坐标系，x 向右、y 向下，纯数值不可变。
 */
data class CornerPoint(val x: Float, val y: Float)

/**
 * 页角插值结果：落点 + 是否被越界钳制过。
 *
 * @property point 钳制后的落点。
 * @property clamped 原始进度落在 [0,1] 之外即为 `true`；上层统计钳制次数留痕。
 */
data class CornerResult(val point: CornerPoint, val clamped: Boolean)

/**
 * 拖页角几何：进度 0..1 线性映射起点 → 终点。
 *
 * 〔口径〕起点 / 终点由上层按翻页方位注入（左上 / 右上页角），本件不判横竖排；
 * 进度是实数 [0,1]，不写百分比。越界进度钳到 [0,1] 后再插值，并标 [CornerResult.clamped]，
 * 不把负进度或超程进度折回另一端。
 */
class PageCorner(
    val start: CornerPoint,
    val end: CornerPoint,
) {

    /**
     * 按进度取页角落点。
     *
     * @param progress 拖拽进度；`<0` 或 `>1` 记钳制。
     */
    fun cornerAt(progress: Float): CornerResult {
        val clamped = progress < 0f || progress > 1f
        val p = progress.coerceIn(0f, 1f)
        val x = start.x + (end.x - start.x) * p
        val y = start.y + (end.y - start.y) * p
        return CornerResult(CornerPoint(x, y), clamped)
    }

    companion object {

        /** 注入起点 / 终点构造插值器。 */
        fun of(start: CornerPoint, end: CornerPoint): PageCorner = PageCorner(start, end)
    }
}
