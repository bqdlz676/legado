package io.legado.app.core.textsim.gram

object GramQuota {

    // 等距抽样控量：shingle 过多时按步长均匀抽取；maxShingles<=0 或未超限原样返回，并保留原有顺序
    fun limit(shingles: List<Shingle>, maxShingles: Int): List<Shingle> {
        if (maxShingles <= 0) return shingles
        if (shingles.size <= maxShingles) return shingles
        val step = (shingles.size + maxShingles - 1) / maxShingles // 向上取整步长，保证抽样数不超过上限
        val kept = ArrayList<Shingle>(maxShingles)
        var i = 0
        while (i < shingles.size) {
            kept.add(shingles[i])
            i += step
        }
        return kept
    }
}
