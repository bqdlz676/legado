package io.legado.app.core.peoplegraph.cluster

/**
 * 聚团簇心回执（不可变视图）。
 *
 * @param faction 簇阵营标签。
 * @param memberIds 簇内成员标识清单，按入参出现顺序保序。
 * @param centerX 簇心横坐标（成员坐标加权平均）。
 * @param centerY 簇心纵坐标。
 * @param iterationRounds 实际执行的簇心迭代轮次；上限截断也照实登记。
 */
data class ClusterCore(
    val faction: String,
    val memberIds: List<String>,
    val centerX: Float,
    val centerY: Float,
    val iterationRounds: Int,
)

/**
 * 簇心迭代纯计算：种子按阵营分组 → 固定轮次「就近分配＋重算簇心」→ 空簇剔除。
 *
 * 浮点口径：簇心为加权算术平均；就近比较用平方欧氏距离，不开方。
 * 容差：坐标比较在测试侧按 1e-5f 量级断言；本件不做容差内合并，避免相邻阵营被误并。
 */
object ClusterCentroid {

    /** 单簇簇心：成员坐标按权重加权平均；空表返回 null，交上层剔除空簇。 */
    fun centroidOf(members: List<ClusterMember>): Pair<Float, Float>? {
        if (members.isEmpty()) return null
        var weightSum = 0
        var weightedX = 0f
        var weightedY = 0f
        members.forEach { member ->
            val w = ClusterRule.sanitizeWeight(member.weight)
            weightSum += w
            weightedX += member.x * w
            weightedY += member.y * w
        }
        // 权重和兜底：理论不可达，防除零出 NaN 污染簇心。
        if (weightSum <= 0) return 0f to 0f
        return weightedX / weightSum.toFloat() to weightedY / weightSum.toFloat()
    }

    /**
     * 固定次数簇心迭代。
     *
     * 边界口径：
     * - 空成员表 → 空回执；[iterations] <= 0 回落 [ClusterRule.DEFAULT_ITERATIONS]；
     * - 种子簇按阵营分组；每轮先就近分配、再按新分配重算簇心；
     * - 迭代后无成员的簇剔除，不进回执；
     * - 入参列表不被修改，出参走只读回执。
     */
    fun refine(members: List<ClusterMember>, iterations: Int): List<ClusterCore> {
        if (members.isEmpty()) return emptyList()
        val safeRounds = if (iterations <= 0) ClusterRule.DEFAULT_ITERATIONS else iterations

        // 种子簇：同阵营成员先聚一团，簇心取团内加权平均。
        var centroids: Map<String, Pair<Float, Float>> = members
            .groupBy { ClusterRule.factionKey(it.faction) }
            .mapValues { (_, ms) -> centroidOf(ms) ?: (0f to 0f) }

        var assigned: Map<String, List<ClusterMember>> = emptyMap()
        var round = 0
        repeat(safeRounds) {
            round += 1
            // 分配步：成员归到最近簇心（平方距离最小）；簇心缺失时回落原阵营。
            val nextAssignment = LinkedHashMap<String, MutableList<ClusterMember>>()
            members.forEach { member ->
                val nearest = centroids.entries.minByOrNull { (_, center) ->
                    squaredDistance(member.x, member.y, center.first, center.second)
                }?.key ?: ClusterRule.factionKey(member.faction)
                nextAssignment.getOrPut(nearest) { mutableListOf() }.add(member)
            }
            assigned = nextAssignment
            // 更新步：按新分配重算簇心；空簇本轮起不再参与下一轮分配。
            centroids = nextAssignment.mapValues { (_, ms) -> centroidOf(ms) ?: (0f to 0f) }
        }

        // 空簇剔除：迭代后无成员的簇不出现在回执。
        return centroids.map { (faction, center) ->
            ClusterCore(
                faction = faction,
                memberIds = assigned[faction].orEmpty().map { it.memberId },
                centerX = center.first,
                centerY = center.second,
                iterationRounds = round,
            )
        }.filter { it.memberIds.isNotEmpty() }.sortedBy { it.faction }
    }

    /** 平方欧氏距离：就近比较不开方，省一次 sqrt；零距离返回 0。 */
    private fun squaredDistance(x: Float, y: Float, cx: Float, cy: Float): Float {
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy
    }
}
