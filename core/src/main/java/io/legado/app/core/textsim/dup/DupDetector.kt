package io.legado.app.core.textsim.dup

import io.legado.app.core.textsim.hash.Fingerprint
import io.legado.app.core.textsim.hash.Hamming

object DupDetector {

    // 两两比较：汉明距离 <= maxHamming 视为疑似；score = 1 - 距离/64；先按 score 降序、再按 (a,b) 升序；maxPairs<=0 不裁
    fun detect(
        items: List<Fingerprint>,
        maxHamming: Int = 3,
        maxPairs: Int = 200
    ): List<DupPair> {
        val pairs = ArrayList<DupPair>()
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                val dist = Hamming.distance(items[i].simhash, items[j].simhash)
                if (dist <= maxHamming) {
                    val score = 1f - dist.toFloat() / 64f
                    pairs.add(DupPair(i, j, score))
                }
            }
        }
        pairs.sortWith(
            compareByDescending<DupPair> { it.score }
                .thenBy { it.a }
                .thenBy { it.b }
        )
        if (maxPairs > 0 && pairs.size > maxPairs) return pairs.subList(0, maxPairs).toList()
        return pairs
    }
}
