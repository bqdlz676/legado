package io.legado.app.core.host.thumb.plan

/**
 * 缩略图执行序编排：一批请求排成解码 / 拉取的先后队列。
 *
 * 规则（口径固定，可复现）：
 * 1. 可视区请求全部排在预取请求之前；
 * 2. 同档位内保持输入先后序（稳定，不重排）；
 * 3. 同书同规格去重：重复条只留一条；若先到的是预取、后到的是可视，升级为可视。
 *
 * 为什么纯排序不做并发：在飞上限、重试退避属于调度层，本件只决定「先谁后谁」。
 */
object ThumbPlanner {

    /**
     * 把请求批次排成执行序；输入表不被改写。
     */
    fun plan(requests: List<ThumbRequest>): List<ThumbRequest> {
        val byKey = LinkedHashMap<String, ThumbRequest>()
        for (request in requests) {
            val existing = byKey[request.dedupKey()]
            when {
                existing == null -> byKey[request.dedupKey()] = request
                existing.priority != RequestPriority.VISIBLE &&
                    request.priority == RequestPriority.VISIBLE -> byKey[request.dedupKey()] = request
            }
        }
        val visible = byKey.values.filter { it.priority == RequestPriority.VISIBLE }
        val prefetch = byKey.values.filter { it.priority == RequestPriority.PREFETCH }
        return visible + prefetch
    }

    /** 编排后各档位条数：可视数、预取数（去重后）。 */
    fun breakdown(requests: List<ThumbRequest>): Pair<Int, Int> {
        val planned = plan(requests)
        val visible = planned.count { it.priority == RequestPriority.VISIBLE }
        return visible to (planned.size - visible)
    }
}
