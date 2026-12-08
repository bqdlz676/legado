package io.legado.app.core.covercolor.sample

/**
 * 量化颜色直方图：key 为 RGB 三通道各取高 4 位压缩成的 12 位整数，value 为出现次数。
 * 适用条件：纯 JVM 数据载体；量化合并相近色，降低书封主色提取的噪声。
 */
data class Histogram(val buckets: Map<Int, Int>) {

    /** 按次数从高到低返回前 n 个量化色 key；n<=0 返回空；次数相同时按 key 升序保证稳定排序。 */
    fun top(n: Int): List<Int> {
        if (n <= 0 || buckets.isEmpty()) return emptyList()
        return buckets.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .take(n)
            .map { it.key }
    }
}
