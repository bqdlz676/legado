package io.legado.app.core.graph.settle.collide

/**
 * 碰撞分离中的刚体快照（不可变纯数据，纯 JVM）。
 *
 * 为什么与 force 包节点分开设：碰撞只关心几何半径与位置，不关心质量/速度；
 * 两套记录各自 FQN 隔离，避免力迭代与几何分离互相绑死。
 *
 * @param index 原始下标：索引顺序推开与留痕回源锚点，不用对象引用做身份。
 * @param radius 几何半径；<=0 由 [effectiveRadius] 按 0 处理，不抛异常。
 */
data class CollisionBody(
    val index: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
) {
    /** 生效半径：负值/NaN 一律归 0，保证半径和口径可预测。 */
    fun effectiveRadius(): Float = if (radius.isNaN() || radius < 0f) 0f else radius
}
