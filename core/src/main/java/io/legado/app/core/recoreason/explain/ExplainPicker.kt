package io.legado.app.core.recoreason.explain

/**
 * 理由挑拣入口：TopN 候选排队，候选内理由按分量挑定；无理由回通用兜底。
 *
 * 〔口径〕
 * 1. 候选排序：分数降序；同分按因子序——取候选首条理由的因子键在 [factorOrder]
 *    中的位次，未列入的因子排末位；仍同分按 id 升序，保证同输入两次结果稳定；
 * 2. 候选内理由：分量降序，同分量按因子键字典序，截断到 [reasonCount]；
 * 3. 无理由候选：挂一条通用兜底句，标记 [ExplainMark.FALLBACK] 并计数；
 * 4. limit ≤0 不截断；reasonCount ≤0 不截断候选内理由；
 * 5. 纯函数：不联网、不读时钟、不持随机源；不修改入参列表。
 */
object ExplainPicker {

    /** 通用兜底理由因子键；与真实因子键命名空间隔离。 */
    const val GENERIC_FACTOR_KEY: String = "__generic__"

    /** 通用兜底句：候选暂无理由时占位，语气中性不指向具体因子。 */
    const val GENERIC_REASON_TEXT: String = "基于你的阅读习惯为你推荐"

    /** 空输入留痕占位键；与真实候选 id 命名空间隔离。 */
    private const val EMPTY_ID: String = "__empty__"

    /**
     * 跑一轮理由挑拣。
     *
     * 为什么收口在本入口：候选清单只由上层注入，本入口不就地改写；排队与分量挑定
     * 只随本入口推进，同输入重复挑拣结论一致。
     *
     * @param candidates 候选清单；空表返空队列 + 空输入留痕
     * @param factorOrder 因子优先级序；前列因子同分排前，未列入排末位
     * @param limit 回传候选上限；≤0 不截断
     * @param reasonCount 单候选理由条数上限；≤0 不截断
     * @return 挑拣回执，含落位队列、兜底计数与逐候选留痕
     */
    fun pick(
        candidates: List<ExplainCandidate>,
        factorOrder: List<String>,
        limit: Int = Int.MAX_VALUE,
        reasonCount: Int = Int.MAX_VALUE,
    ): ExplainResult {
        if (candidates.isEmpty()) {
            return ExplainResult(
                items = emptyList(),
                fallbackCount = 0,
                trace = listOf(
                    ExplainTraceEntry(EMPTY_ID, ExplainMark.EMPTY_INPUT, "候选为空，无理由可挑拣"),
                ),
            )
        }

        val ordered = candidates.sortedWith(
            compareByDescending<ExplainCandidate> { it.score }
                .thenBy { primaryRank(it, factorOrder) }
                .thenBy { it.id },
        )

        val picked = if (limit > 0) ordered.take(limit) else ordered

        val items = mutableListOf<ExplainedItem>()
        val trace = mutableListOf<ExplainTraceEntry>()
        var fallbackCount = 0

        for (candidate in picked) {
            val reasons = trimReasons(candidate.reasons, reasonCount)
            if (reasons.isEmpty()) {
                // 无可用理由：通用兜底句占位，不留空理由槽；计数与留痕同步。
                fallbackCount += 1
                val generic = ExplainReason(
                    factorKey = GENERIC_FACTOR_KEY,
                    text = GENERIC_REASON_TEXT,
                    weight = 0.0,
                )
                items.add(
                    ExplainedItem(
                        candidateId = candidate.id,
                        score = candidate.score,
                        reasons = listOf(generic),
                        mark = ExplainMark.FALLBACK,
                    ),
                )
                trace.add(
                    ExplainTraceEntry(
                        candidateId = candidate.id,
                        mark = ExplainMark.FALLBACK,
                        detail = "候选暂无可用理由，挂通用兜底句",
                    ),
                )
            } else {
                items.add(
                    ExplainedItem(
                        candidateId = candidate.id,
                        score = candidate.score,
                        reasons = reasons,
                        mark = ExplainMark.PICKED,
                    ),
                )
                trace.add(
                    ExplainTraceEntry(
                        candidateId = candidate.id,
                        mark = ExplainMark.PICKED,
                        detail = "自带理由按分量挑定 ${reasons.size} 条",
                    ),
                )
            }
        }

        return ExplainResult(
            items = items.toList(),
            fallbackCount = fallbackCount,
            trace = trace.toList(),
        )
    }

    /** 候选内理由：分量降序、同分量因子键字典序，再按条数上限截断。 */
    private fun trimReasons(
        reasons: List<ExplainReason>,
        reasonCount: Int,
    ): List<ExplainReason> {
        val sorted = reasons.sortedWith(
            compareByDescending<ExplainReason> { it.weight }.thenBy { it.factorKey },
        )
        return if (reasonCount > 0) sorted.take(reasonCount) else sorted
    }

    /** 候选主因子位次：取分量最高理由的因子键；无理由排到所有有理由候选之后。 */
    private fun primaryRank(candidate: ExplainCandidate, factorOrder: List<String>): Int {
        val primary = candidate.reasons
            .maxByOrNull { it.weight }
            ?.factorKey
            ?: return factorOrder.size + 1
        val idx = factorOrder.indexOf(primary)
        return if (idx >= 0) idx else factorOrder.size
    }
}
