package io.legado.app.contrast.engine

import io.legado.app.contrast.ui.VerticalCell
import io.legado.app.core.text.layout.vertical.VerticalLayout
import io.legado.app.core.text.layout.vertical.VerticalMetrics

/**
 * GL-013 唯一排版门面：app 层只许经本件引用 Legado 排版引擎（io.legado.app.core.text.*）。
 * 为什么只暴露「竖排一页」一个入口：对照版当前只用竖排；把引擎 857 个类的 API 面全透传给 UI，
 * 等于把 GL-013 刚收干净的边界又糊回去。横排/分页/断行将来按需加方法，不改此约。
 */
object LayoutEngine {

    /** 一页的引擎布局结果：竖排网格字格 + 引擎自报的兜底告警（非法规格退化时非空，不抛异常）。 */
    data class EnginePage(
        val cells: List<VerticalCell>,
        val warnings: List<String>,
    )

    /**
     * 竖排一页：把 px 口径换成引擎的「格」口径（一字身 = 1 格）。
     * rowPitch / colPitch 已是 px 步距，charSize 是 px 字身，比值即引擎的格距。
     * 引擎本身不管列数上限：调用方先按 cols×rows 切好页再传进来。
     */
    fun verticalPage(
        pageText: String,
        charSize: Float,
        rowPitch: Float,
        colPitch: Float,
        rows: Int,
    ): EnginePage {
        val metrics = VerticalMetrics(
            charHeight = 1f,
            charGap = (rowPitch / charSize) - 1f,
            columnWidth = 1f,
            columnGap = (colPitch / charSize) - 1f,
            columnCapacity = rows.coerceAtLeast(1),
        )
        val res = VerticalLayout.layout(pageText, metrics)
        val pitch = metrics.rowPitch
        val cells = res.chars.map { pc ->
            VerticalCell(
                index = pc.point.charIndex,
                ch = pc.char.toString(),
                col = pc.point.column,
                // 引擎给 yStart = row × rowPitch（格）；四舍五入回 row，避免浮点尾差把 0 行算成 -1。
                row = kotlin.math.round(pc.point.yStart / pitch).toInt(),
            )
        }
        return EnginePage(cells, res.warnings)
    }
}