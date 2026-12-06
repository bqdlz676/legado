package io.legado.app.core.host.thumb.plan

/**
 * 缩略图预取窗口：以当前在册书为中心，向前 / 向后各取 N 本进预取队列。
 *
 * 边界口径：
 * - 中心下标越界先夹到 [0, count-1]；count ≤0 返回空表；
 * - 窗口下标越界（头前 / 尾后）直接丢弃，不补位、不循环回绕；
 * - 出队顺序固定为 后1、前1、后2、前2……（紧邻先备），与章节预取同口径，确定可复现。
 */
object ThumbPrefetch {

    /**
     * 计算预取下标表。
     *
     * @param center 当前书下标；越界夹到册数范围内。
     * @param count 在册书总数；≤0 返回空表。
     * @param prevN 向前窗口册数；负数按 0 处理。
     * @param nextN 向后窗口册数；负数按 0 处理。
     */
    fun window(center: Int, count: Int, prevN: Int, nextN: Int): List<Int> {
        if (count <= 0) return emptyList()
        val prev = maxOf(0, prevN)
        val next = maxOf(0, nextN)
        val c = center.coerceIn(0, count - 1)
        val result = mutableListOf<Int>()
        var step = 1
        while (step <= maxOf(prev, next)) {
            val forward = c + step
            if (step <= next && forward < count) result.add(forward)
            val backward = c - step
            if (step <= prev && backward >= 0) result.add(backward)
            step += 1
        }
        return result
    }

    /** 对称窗口便捷重载：前后各 [n] 本。 */
    fun around(center: Int, count: Int, n: Int): List<Int> = window(center, count, n, n)
}
