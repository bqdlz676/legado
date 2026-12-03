package io.legado.app.core.text.layout.topo

/**
 * 单个包的接线优先级条目。
 *
 * @property inDegree 图内入度（被多少包依赖）；
 * @property externalCallers 图外调用方数（上层/资产侧接线计数）；
 * @property score 两者之和，分高者先接线；
 * @property orphan 入度为 0 且图外也无调用方——没人接的件，需上层回头补线。
 */
data class WiringEntry(
    val pkg: String,
    val inDegree: Int,
    val externalCallers: Int,
    val score: Int,
    val orphan: Boolean,
)

/**
 * 接线优先级表：按「入度 + 外部调用方数」降序；同分按包名字典序升序，稳定可复现。
 *
 * 口径边界：排名只覆盖邻接表里的包；外部调用方表缺项按 0 计，传空表不抛。
 */
data class WiringRank(
    val ranked: List<WiringEntry>,
    val orphanCount: Int,
) {
    companion object {
        /**
         * @param externalCallers 包名 → 图外调用方数；null / 空表均按空处理。
         */
        fun rank(
            graph: DepGraph,
            externalCallers: Map<String, Int>? = emptyMap(),
        ): WiringRank {
            val callers = externalCallers.orEmpty()
            val entries = graph.packages().map { pkg ->
                val inDeg = graph.inDegree(pkg)
                val ext = (callers[pkg] ?: 0).coerceAtLeast(0)
                val orphan = inDeg == 0 && ext == 0
                WiringEntry(
                    pkg = pkg,
                    inDegree = inDeg,
                    externalCallers = ext,
                    score = inDeg + ext,
                    orphan = orphan,
                )
            }
            val sorted = entries.sortedWith(
                compareByDescending<WiringEntry> { it.score }
                    .thenBy { it.pkg },
            )
            return WiringRank(
                ranked = sorted,
                orphanCount = sorted.count { it.orphan },
            )
        }
    }
}
