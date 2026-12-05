package io.legado.app.core.a2.selmatch2

/**
 * 特异性三元组（ID 数、类 / 属性 / 伪类数、标签数），按 CSS 优先级字典序比较。
 *
 * 为什么单列值件：匹配内核只负责计数，比较口径收敛在本件；三元组不可变，
 * 加法与比较均为纯函数。
 */
data class SelSpecTriple2(
    val id: Int,
    val cls: Int,
    val tag: Int,
) : Comparable<SelSpecTriple2> {

    companion object {
        /** 零基线：无任何命中计数。 */
        val ZERO: SelSpecTriple2 = SelSpecTriple2(0, 0, 0)

        /** 逐分量求和；负值先钳到 0，避免解析残段把计数打成负数。 */
        fun add(a: SelSpecTriple2, b: SelSpecTriple2): SelSpecTriple2 = SelSpecTriple2(
            id = (a.id + b.id).coerceAtLeast(0),
            cls = (a.cls + b.cls).coerceAtLeast(0),
            tag = (a.tag + b.tag).coerceAtLeast(0),
        )

        /** 字典序比较：先 ID，再类，后标签；返回 -1 / 0 / 1。 */
        fun compare(a: SelSpecTriple2, b: SelSpecTriple2): Int = when {
            a.id != b.id -> a.id.compareTo(b.id)
            a.cls != b.cls -> a.cls.compareTo(b.cls)
            else -> a.tag.compareTo(b.tag)
        }
    }

    override fun compareTo(other: SelSpecTriple2): Int = compare(this, other)
}
