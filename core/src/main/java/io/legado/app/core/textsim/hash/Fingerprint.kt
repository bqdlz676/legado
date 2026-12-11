package io.legado.app.core.textsim.hash

// 章节指纹：simhash 供快速汉明近邻召回，gramHashes 供 Jaccard 复核，两条路径互补降低误判
data class Fingerprint(val simhash: Long, val gramHashes: Set<Int>)
