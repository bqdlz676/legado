package io.legado.app.core.scrollletter.threadbind

/**
 * 装订分栏纯函数 · 栏距均分与栏槽落位（无状态、无随机）。
 * 为什么单列：均分公式是「各栏等宽、栏距相等」判据的计算端口；门面只取结果、不内联公式，
 * 便于单测对栏宽相等与栏距一致单独回源。
 */

/**
 * 单栏槽位（不可变）。
 * @param index 栏序（0 起，从装订侧往翻口排）。
 * @param xCells 栏左缘（格，相对页缘）。
 * @param widthCells 栏宽（格）。
 */
data class ThreadBindSlot(
    val index: Int,
    val xCells: Float,
    val widthCells: Float,
)

/**
 * 均分栏宽与栏槽排布纯函数集合；同输入两次推演逐位一致。
 */
object ThreadBindColumns {

    /**
     * 算单栏宽：版心宽扣全部栏距后均分给各栏；不向下取整，尾差留待接线层描边消化。
     * @param innerWidth 版心宽（格）。
     * @param gutterCells 栏间距（格）。
     * @param columnCount 栏数。
     * @return 单栏宽（格）。
     */
    fun columnWidth(innerWidth: Float, gutterCells: Float, columnCount: Int): Float {
        val totalGutter = gutterCells * (columnCount - 1)
        return (innerWidth - totalGutter) / columnCount
    }

    /**
     * 从版心左缘起逐栏落槽：栏宽一致、栏距一致，槽位按栏序递增。
     * @param innerWidth 版心宽（格）。
     * @param gutterCells 栏间距（格）。
     * @param columnCount 栏数。
     * @param leftEdge 版心左缘（格，已计入镜像边距）。
     * @return 栏槽序列，序号与栏序对应。
     */
    fun slots(
        innerWidth: Float,
        gutterCells: Float,
        columnCount: Int,
        leftEdge: Float,
    ): List<ThreadBindSlot> {
        val width = columnWidth(innerWidth, gutterCells, columnCount)
        val out = ArrayList<ThreadBindSlot>(columnCount)
        var x = leftEdge
        for (i in 0 until columnCount) {
            out.add(ThreadBindSlot(i, x, width))
            // 栏间夹一份栏距；末栏之后不再补栏距。
            x += width + gutterCells
        }
        return out
    }
}
