package io.legado.app.core.recommenddeepen.coldstart

/**
 * 冷启动兜底结果回执。纯 JVM 只读数据。
 *
 * @param items 兜底队列；按混合分降序，同分按 id 升序，已截断到 limit。
 * @param trace 逐候选口径留痕，含去重丢弃记录。
 * @param dedupedCount 去重丢弃的重复候选数；保留首次出现的一条。
 */
data class ColdResult(
    val items: List<ColdScored>,
    val trace: List<ColdTraceEntry>,
    val dedupedCount: Int,
)

/**
 * 冷启动兜底入口：无历史画像时，按热度 + 新鲜度混合分排队，结果去重保首条。
 *
 * 〔口径〕
 * 1. 去重按 id 保首条：后出现的重复项丢弃并留痕，不覆盖首条的资料；
 * 2. 热度缺失 / 时间戳不可信分别留痕；评分口径见 [ColdScore]；
 * 3. 排序：混合分降序，同分 id 升序，保证同输入两次队列稳定；
 * 4. limit ≤0 视为不截断；超出候选数时按实际数量落位；
 * 5. 纯函数：不联网、不读时钟、不持随机源；不修改入参列表。
 */
object ColdFallback {

    /** 空输入留痕占位键；与真实候选 id 命名空间隔离。 */
    private const val EMPTY_ID: String = "__empty__"

    /**
     * 跑一轮冷启动兜底排队。
     *
     * @param items 候选清单；空表直接返空队列 + 空输入留痕
     * @param nowMs 当前时刻戳，调用方注入；新鲜度衰减以此为基准
     * @param limit 回传队列上限；≤0 不截断
     * @return 兜底回执，含队列、留痕与去重计数
     */
    fun recommend(
        items: List<ColdItem>,
        nowMs: Long,
        limit: Int = Int.MAX_VALUE,
    ): ColdResult {
        if (items.isEmpty()) {
            return ColdResult(
                items = emptyList(),
                trace = listOf(
                    ColdTraceEntry(EMPTY_ID, ColdReason.EMPTY_INPUT, "候选为空，冷启动兜底无队列可排"),
                ),
                dedupedCount = 0,
            )
        }

        val seen = mutableSetOf<String>()
        val scored = mutableListOf<ColdScored>()
        val trace = mutableListOf<ColdTraceEntry>()
        var dedupedCount = 0

        for (item in items) {
            if (!seen.add(item.id)) {
                // 重复 id：丢弃后到者，首条资料保留；留痕供回放核对。
                dedupedCount += 1
                trace.add(
                    ColdTraceEntry(
                        id = item.id,
                        reason = ColdReason.DEDUPED,
                        detail = "重复候选去重丢弃，保留首条",
                    ),
                )
                continue
            }

            val score = ColdScore.blend(
                heat = item.heat,
                freshMs = item.freshMs,
                nowMs = nowMs,
            )
            scored.add(ColdScored(item = item, score = score))

            when {
                item.heatMissing() -> trace.add(
                    ColdTraceEntry(item.id, ColdReason.HEAT_NEUTRAL, "热度缺失，按中性分混合"),
                )
                !isFreshUsable(item.freshMs, nowMs) -> trace.add(
                    ColdTraceEntry(item.id, ColdReason.FRESH_NEUTRAL, "时间戳不可信，新鲜度按中性分混合"),
                )
                else -> trace.add(
                    ColdTraceEntry(item.id, ColdReason.BLENDED, "热度与新鲜度实算混合"),
                )
            }
        }

        val ordered = scored.sortedWith(
            compareByDescending<ColdScored> { it.score }.thenBy { it.item.id },
        )
        val capped = if (limit > 0) ordered.take(limit) else ordered

        return ColdResult(
            items = capped.toList(),
            trace = trace.toList(),
            dedupedCount = dedupedCount,
        )
    }

    /** 时间戳是否可用于新鲜度计算；与 [ColdScore.freshness] 的中性支路同口径。 */
    private fun isFreshUsable(freshMs: Long, nowMs: Long): Boolean =
        freshMs > 0L && nowMs - freshMs >= 0L
}
