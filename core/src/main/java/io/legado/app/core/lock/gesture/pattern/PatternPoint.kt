package io.legado.app.core.lock.gesture.pattern

/**
 * 九点图坐标常量与纯几何助手（W625 · 手势点序校验）。
 *
 * 〔本件定位〕3×3 点阵编号 1..9，按行优先：1 2 3 / 4 5 6 / 7 8 9；行、列、跨点
 * 中点全部由编号纯算得出，本件不持任何可变状态。
 * 〔为何收口一处〕行列换算与中点判定要在规则校验多处复用，公式集中在此避免各写
 * 一份导致口径漂移。
 */
object PatternPoint {

    /** 点阵边长：三行三列，共九点。 */
    const val GRID_SIZE: Int = 3

    /** 编号下界；越界输入先钳到此值，不抛异常。 */
    const val MIN_DOT: Int = 1

    /** 编号上界；越界输入先钳到此值，不抛异常。 */
    const val MAX_DOT: Int = 9

    /** 强手势最少点数；不足此长度判弱（判弱理由见 [PatternValidator] 规则 4）。 */
    const val MIN_STRONG_LENGTH: Int = 4

    /** 编号钳制：<1 归 1，>9 归 9；边界值不抛异常，由结论留痕说明。 */
    fun clamp(dot: Int): Int = when {
        dot < MIN_DOT -> MIN_DOT
        dot > MAX_DOT -> MAX_DOT
        else -> dot
    }

    /** 行号（0..2），按行优先换算。 */
    fun rowOf(dot: Int): Int = (clamp(dot) - 1) / GRID_SIZE

    /** 列号（0..2），按行优先换算。 */
    fun colOf(dot: Int): Int = (clamp(dot) - 1) % GRID_SIZE

    /**
     * 跨点中点：仅当 a、b 同行隔一列、同列隔一行、或对角隔一格时存在中点；
     * 相邻点（步长 1）与不穿点的斜向返回 null。
     * 〔为何只认对称中点〕九点手势连线规则里，只有被径直穿过的中间点必须先已选中；
     * 非对称斜线不经过任何点阵节点，不产生中点约束。
     */
    fun middleBetween(a: Int, b: Int): Int? {
        val ra = rowOf(a)
        val ca = colOf(a)
        val rb = rowOf(b)
        val cb = colOf(b)
        val dr = rb - ra
        val dc = cb - ca
        if (dr == 0 && dc == 0) return null // 同一点不存在中点
        if (dr % 2 != 0 || dc % 2 != 0) return null // 行列差为奇数，连线不穿点
        val absDr = if (dr < 0) -dr else dr
        val absDc = if (dc < 0) -dc else dc
        if (absDr > 2 || absDc > 2) return null // 超出 3×3 跨度，不可能穿中间点
        val midRow = (ra + rb) / 2
        val midCol = (ca + cb) / 2
        return midRow * GRID_SIZE + midCol + 1
    }
}
