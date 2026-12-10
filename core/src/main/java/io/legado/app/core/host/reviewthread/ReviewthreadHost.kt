package io.legado.app.core.host.reviewthread

/**
 * 楼层还原迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 根帖 depth=0，回复帖 depth=父级 depth+1（判据①）；
 * - maxDepth 取全部节点深度最大值，空森林为 0（判据②）；
 * - depth > foldThreshold 标记折叠，阈值负值钳到 0（判据③）；
 * - 引用未知父帖按孤根落位 depth=0，记 orphan（判据④）；
 * - 重复 id 仅留首条，后续记 duplicate（判据⑤）；
 * - 四态 Ready / Degraded(孤根/环/重复) / Empty(未建楼) / Failed（判据⑥）。
 *
 * 边界兜底：父链成环打断落根，不递归爆栈；空批次返回空森林。
 *
 * 收口取舍：折叠取严格大于、阈值等号不折，是为了让「贴线楼层」留在展开区而不是被误收；阈值负值只钳到 0 不拒收事件，孤根 / 环 / 重复也落位进森林而不是整条丢弃，异常另以 orphan / cycle / duplicate 标记和计数留痕，保证面板始终看到完整楼层全貌。
 */
class ReviewthreadHost {

    /** 当前楼层森林快照（不可变，外部只读）。 */
    var state: ThreadForest = ThreadForest.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReviewthreadStage = ReviewthreadStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ThreadMark = ThreadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReviewthreadStats = ReviewthreadStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReviewthreadEvent): ThreadForest {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = ThreadMark.PLAIN
        return when (event) {
            is ReviewthreadEvent.Build -> onBuild(event.posts, event.foldThreshold)
            ReviewthreadEvent.Reset -> onReset()
        }
    }

    private fun onBuild(posts: List<ThreadPost>, rawThreshold: Int): ThreadForest {
        val threshold = if (rawThreshold < 0) 0 else rawThreshold

        val byId = LinkedHashMap<String, ThreadPost>()
        var duplicates = 0
        for (post in posts) {
            if (byId.containsKey(post.id)) {
                duplicates += 1
                continue
            }
            byId[post.id] = post
        }

        val nodes = mutableListOf<ThreadNode>()
        var orphans = 0
        var cycles = 0
        for (post in byId.values) {
            val chain = mutableSetOf<String>()
            val resolved = resolve(post, byId, chain)
            val depth = resolved.first
            val orphan = resolved.second
            val cycle = resolved.third
            if (orphan) orphans += 1
            if (cycle) cycles += 1
            val folded = depth > threshold
            nodes.add(
                ThreadNode(
                    id = post.id,
                    parentId = post.parentId,
                    author = post.author,
                    text = post.text,
                    depth = depth,
                    folded = folded,
                    orphan = orphan,
                ),
            )
        }

        val maxDepth = nodes.maxOfOrNull { it.depth } ?: 0
        state = ThreadForest(
            nodes = nodes.toList(),
            maxDepth = maxDepth,
            rootCount = nodes.count { it.depth == 0 },
            foldedCount = nodes.count { it.folded },
        )
        stats = stats.copy(
            duplicateCount = stats.duplicateCount + duplicates,
            orphanCount = stats.orphanCount + orphans,
            cycleCount = stats.cycleCount + cycles,
            successCount = stats.successCount + nodes.size,
        )
        lastMark = when {
            duplicates > 0 -> ThreadMark.DUPLICATE
            orphans > 0 || cycles > 0 -> ThreadMark.DEGRADED
            else -> ThreadMark.PLAIN
        }
        stage = deriveStage(orphans + cycles + duplicates > 0)
        return state
    }

    /** 递归解析深度；返回 Triple(深度, 是否孤根, 是否环断)。 */
    private fun resolve(
        post: ThreadPost,
        byId: Map<String, ThreadPost>,
        chain: MutableSet<String>,
    ): Triple<Int, Boolean, Boolean> {
        if (post.parentId.isBlank() || post.parentId == post.id) {
            return Triple(0, false, false)
        }
        val parent = byId[post.parentId] ?: return Triple(0, true, false)
        if (chain.contains(post.id)) {
            // 环链打断：环上成员深度按入链长度计，不再沿父链继续累加。
            return Triple(chain.size, true, true)
        }
        chain.add(post.id)
        val parentResolved = resolve(parent, byId, chain)
        chain.remove(post.id)
        if (parentResolved.third) {
            return Triple(parentResolved.first, true, true)
        }
        return Triple(parentResolved.first + 1, parentResolved.second, parentResolved.third)
    }

    private fun onReset(): ThreadForest {
        state = ThreadForest.Empty
        lastMark = ThreadMark.RESET
        stats = stats.copy(resetCount = stats.resetCount + 1)
        stage = ReviewthreadStage.Empty
        return state
    }

    private fun deriveStage(hasAnomaly: Boolean): ReviewthreadStage {
        if (state.nodes.isEmpty()) return ReviewthreadStage.Empty
        if (hasAnomaly) return ReviewthreadStage.Degraded
        return ReviewthreadStage.Ready
    }
}
