package io.legado.app.core.compute.mat2

import kotlin.math.sqrt

/**
 * 向量基础运算：点积、范数、归一化。本件只依赖 kotlin.math，不引用其他 compute 包类型。
 */
object Dot {

    /**
     * 点积：两向量逐位相乘求和。
     *
     * 兜底：长度不一致按较短者截断对齐；长度为 0 返 0.0，不抛异常。
     */
    fun dot(xs: DoubleArray, ys: DoubleArray): Double {
        val n = minOf(xs.size, ys.size)
        var sum = 0.0
        for (i in 0 until n) sum += xs[i] * ys[i]
        return sum
    }

    /** 欧氏范数；零向量范数为 0。 */
    fun norm(v: DoubleArray): Double = sqrt(dot(v, v))

    /**
     * 归一化：返回单位向量副本。
     *
     * 兜底：范数为 0（含全零与空向量）时返回同形零向量副本，不做除零；
     * 空向量返回空数组副本。
     */
    fun normalize(v: DoubleArray): DoubleArray {
        val n = norm(v)
        if (n == 0.0) return v.copyOf()
        val out = DoubleArray(v.size)
        for (i in v.indices) out[i] = v[i] / n
        return out
    }
}
