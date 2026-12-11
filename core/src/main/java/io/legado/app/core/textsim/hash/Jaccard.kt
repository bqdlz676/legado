package io.legado.app.core.textsim.hash

object Jaccard {

    // Jaccard 相似度：交集 / 并集；并集为空（两份空集）按完全相似记 1f，结果夹在 0f..1f 防浮点越界
    fun of(a: Set<Int>, b: Set<Int>): Float {
        val intersect = a.intersect(b).size
        val union = a.size + b.size - intersect
        if (union == 0) return 1f
        val sim = intersect.toFloat() / union
        return when {
            sim < 0f -> 0f
            sim > 1f -> 1f
            else -> sim
        }
    }
}
