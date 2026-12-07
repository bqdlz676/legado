package io.legado.app.core.syncquota.report

/**
 * 用量快照（不可变）：按类型分组的已用量 + 采样时刻。
 * 缺类型按 0 计，不抛缺键异常；快照本身不含历史，峰值与环比另由专门件保留。
 *
 * @param byKind 类型短名 → 已用量。
 * @param sampledAtMs 采样时刻（毫秒）；调用方入参，不读系统钟。
 */
data class UsageSnapshot(
    val byKind: Map<String, Int>,
    val sampledAtMs: Long,
) {
    /** 取某类型用量；映射缺项归 0。 */
    fun countOf(kind: String): Int = byKind[kind] ?: 0

    /** 全类型合计；负值入参在构造处已钳 0，这里再兜底一次。 */
    val total: Int get() = byKind.values.sumOf { it.coerceAtLeast(0) }

    companion object {
        /** 空快照：全 0；时刻由入参传入。 */
        fun empty(atMs: Long): UsageSnapshot = UsageSnapshot(emptyMap(), atMs)

        /** 规整构造：剔 0 项与负值，避免快照带噪声余量。 */
        fun of(raw: Map<String, Int>, atMs: Long): UsageSnapshot {
            val cleaned = raw.filterValues { it > 0 }
            return UsageSnapshot(cleaned, atMs)
        }
    }
}
