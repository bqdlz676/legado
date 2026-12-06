package io.legado.app.core.recommenddeepen.diversify

/**
 * 多样性重排结果回执。纯 JVM 只读数据。
 *
 * @param ordered 重排后候选序；与输入候选一一对应，不丢候选。
 * @param trace 逐候选落位留痕；空输入时含一条 [DiversifyReason.EMPTY_INPUT]。
 * @param relaxed 是否触发过放宽档；true 表示严格档曾选不满。
 * @param deferredCount 撞上限让位、最终经放宽档落位的候选数。
 */
data class DiversifyResult(
    val ordered: List<DiversifyItem>,
    val trace: List<DiversifyTraceEntry>,
    val relaxed: Boolean,
    val deferredCount: Int,
)

/**
 * 多样性重排入口：按分数降序贪心选取，同类连续不超上限；选不满时放宽约束兜底。
 *
 * 〔口径〕
 * 1. 初始序：分数降序，同分按 id 升序，保证同输入两次重排结果稳定；
 * 2. 贪心每轮取剩余候选中分数最高的「合规」项：与上一项不同类，或同类连续未达上限；
 * 3. 严格档下剩余候选全部撞上限 → 触发放宽档，解除连续上限取最高分候选，留痕；
 * 4. 候选全量落位：放宽只改约束不丢候选，输出条数恒等于输入条数；
 * 5. 纯函数：不联网、不读时钟、不持随机源；不修改入参列表。
 */
object DiversifyReorder {

    /** 空输入留痕占位键；与真实候选 id 命名空间隔离。 */
    private const val EMPTY_ID: String = "__empty__"

    /**
     * 跑一轮多样性重排。
     *
     * @param items 待排候选；空表直接返空序 + 空输入留痕
     * @param cap 同类连续上限约束
     * @return 重排回执，含最终序、逐候选留痕与放宽标记
     */
    fun reorder(items: List<DiversifyItem>, cap: DiversifyCap): DiversifyResult {
        if (items.isEmpty()) {
            return DiversifyResult(
                ordered = emptyList(),
                trace = listOf(
                    DiversifyTraceEntry(EMPTY_ID, DiversifyReason.EMPTY_INPUT, "输入候选为空，无重排可做"),
                ),
                relaxed = false,
                deferredCount = 0,
            )
        }

        // 分数降序 → 同分 id 升序；拷贝为可变待选表，不回写入参。
        val pending = items.sortedWith(
            compareByDescending<DiversifyItem> { it.score }.thenBy { it.id },
        ).toMutableList()

        val ordered = mutableListOf<DiversifyItem>()
        val trace = mutableListOf<DiversifyTraceEntry>()
        val deferredTraced = mutableSetOf<String>()
        var lastCategory: String? = null
        var run = 0
        var relaxed = false
        var deferredCount = 0

        while (pending.isNotEmpty()) {
            val eligibleIndex = pending.indexOfFirst { item ->
                lastCategory == null || item.category != lastCategory || run < cap.maxConsecutive
            }

            if (eligibleIndex >= 0) {
                // 撞上限被让位的前缀候选：逐个补 DEFERRED_CAP 留痕，同一只记一次。
                for (blocked in pending.subList(0, eligibleIndex)) {
                    if (deferredTraced.add(blocked.id)) {
                        trace.add(
                            DiversifyTraceEntry(
                                id = blocked.id,
                                reason = DiversifyReason.DEFERRED_CAP,
                                detail = "同类连续已达上限，本轮让位，分类 ${blocked.category}",
                            ),
                        )
                    }
                }
                // 严格档命中合规项：按当前待选序（分数降序）落位。
                val item = pending.removeAt(eligibleIndex)
                if (lastCategory == item.category) {
                    run += 1
                } else {
                    lastCategory = item.category
                    run = 1
                }
                ordered.add(item)
                trace.add(
                    DiversifyTraceEntry(
                        id = item.id,
                        reason = DiversifyReason.KEPT,
                        detail = "严格档落位，分类 ${item.category}",
                    ),
                )
            } else {
                // 严格档选不满：剩余候选全部撞同类连续上限；放宽上限兜底，逐条落位。
                relaxed = true
                val item = pending.removeAt(0)
                deferredCount += 1
                if (lastCategory == item.category) {
                    run += 1
                } else {
                    lastCategory = item.category
                    run = 1
                }
                ordered.add(item)
                trace.add(
                    DiversifyTraceEntry(
                        id = item.id,
                        reason = DiversifyReason.RELAXED_PICK,
                        detail = "严格档选不满，放宽同类连续上限后落位，分类 ${item.category}",
                    ),
                )
            }
        }

        return DiversifyResult(
            ordered = ordered.toList(),
            trace = trace.toList(),
            relaxed = relaxed,
            deferredCount = deferredCount,
        )
    }
}
