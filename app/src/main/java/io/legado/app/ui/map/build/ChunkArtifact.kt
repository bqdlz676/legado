package io.legado.app.ui.map.build

/**
 * 单区块产物：五阶段产物按固定顺序排列，附区块种子、状态与稳定摘要。
 *
 * 摘要用于断点恢复比对与隔离判定；同种子同坐标必须得到同一摘要。
 */
data class ChunkArtifact(
    val coord: ChunkCoord,
    val seed: Long,
    val stages: List<StageArtifact>,
    val state: ChunkState,
    val error: String? = null,
) {

    /** 稳定摘要：坐标 + 种子 + 各阶段摘要按固定顺序拼接后做 FNV-1a 64。 */
    val summary: String = summary(coord, seed, stages)

    /** 取指定阶段摘要；缺阶段返回 null。 */
    fun stageSummary(stage: Stage): String? = stages.firstOrNull { it.stage == stage }?.summary()

    companion object {

        fun summary(coord: ChunkCoord, seed: Long, stages: List<StageArtifact>): String {
            val sb = StringBuilder()
            sb.append(coord.summaryKey).append('|').append(seed)
            stages.forEach { sb.append('|').append(it.summary()) }
            return fnv1aHex(sb.toString())
        }

        private fun fnv1aHex(input: String): String {
            var hash = FNV_OFFSET
            for (ch in input) {
                hash = hash xor ch.code.toLong()
                hash = hash * FNV_PRIME
            }
            return hash.toULong().toString(16)
        }

        private const val FNV_OFFSET: Long = -3750763034362895579L
        private const val FNV_PRIME: Long = 1099511628211L
    }
}
