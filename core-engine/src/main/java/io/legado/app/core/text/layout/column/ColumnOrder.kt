package io.legado.app.core.text.layout.column

/**
 * 栏序：把逻辑栏序号按书写模式排成阅读顺序。
 *
 * 〔次序口径〕横排序号 0..n−1 自左向右；竖排序号 0..n−1 自右向左（序号 0 落最右）。
 * 本件只给次序，不分配 x 坐标；落点几何归 [ColumnBox]，栏宽归 [ColumnSpec]。
 * 栏序在跨栏切分后仍须连续：前段 / 后段挂回原序号，翻页接力只认本序。
 *
 * @property order 阅读序上的栏序号列表，首项即起排栏。
 */
class ColumnOrder private constructor(private val order: List<Int>) {

    /** 栏数。 */
    val size: Int get() = order.size

    /** 阅读序上的栏序号副本（防外部改写内部列表）。 */
    fun asList(): List<Int> = order.toList()

    /** 阅读序第 pos 位的栏序号；越界返回 null，不抛越界异常。 */
    fun at(pos: Int): Int? = order.getOrNull(pos)

    /**
     * 当前栏在阅读序上的下一栏；已到末栏、序号不在序中、序为空时返回 null，不越界。
     */
    fun next(index: Int): Int? {
        val pos = order.indexOf(index)
        return if (pos >= 0 && pos < order.size - 1) order[pos + 1] else null
    }

    companion object {

        /**
         * 按模式排栏序。count ≤0 退空序（不造空栏）；竖排把序号列表反向给出。
         */
        fun order(count: Int, vertical: Boolean): ColumnOrder {
            val n = count.coerceAtLeast(0)
            val list = if (vertical) {
                (n - 1 downTo 0).toList()
            } else {
                (0 until n).toList()
            }
            return ColumnOrder(list)
        }
    }
}
