package io.legado.app.core.a2.tag2

/**
 * 取舍决议：胜出策略、其余候选与是否发生同优先级破平。
 *
 * @param chosenId 胜出策略标识
 * @param runnersUp 其余候选标识（按取舍次序排列）
 * @param tieBroken 胜出是否来自同优先级内的字典序破平
 */
data class ArbiterDecision(
    val chosenId: String,
    val runnersUp: List<String>,
    val tieBroken: Boolean,
)

/**
 * 优先级仲裁支路：多规则命中时按优先级降序、同优先级按标识升序做确定性取舍。
 *
 * 为什么破平规则写死在比较器里：标签匹配要求同输入两次仲裁结果一致，不能依赖集合遍历
 * 的偶然次序；优先级相同再按 id 字典序，次序全序可复现。
 */
object PriorityArbiter {

    /**
     * 从候选 [policies] 中选出胜出策略；候选为空由上层兜底，不在此处理。
     */
    fun choose(policies: List<TagPolicy>): TagPolicy = ordered(policies).first()

    /**
     * 出完整仲裁决议：胜出者、其余候选与是否破平。
     */
    fun decide(policies: List<TagPolicy>): ArbiterDecision {
        val ordered = ordered(policies)
        val winner = ordered.first()
        val tieBroken = policies.count { it.priority == winner.priority } > 1
        return ArbiterDecision(
            chosenId = winner.id,
            runnersUp = ordered.drop(1).map { it.id },
            tieBroken = tieBroken,
        )
    }

    /** 取舍比较器：优先级降序在前，同优先级标识升序在后。 */
    private fun ordered(policies: List<TagPolicy>): List<TagPolicy> =
        policies.sortedWith(
            compareByDescending<TagPolicy> { it.priority }
                .thenBy { it.id },
        )
}
