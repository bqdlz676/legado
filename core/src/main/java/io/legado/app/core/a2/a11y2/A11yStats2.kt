package io.legado.app.core.a2.a11y2

/**
 * 焦点规划画像只读快照：就绪项数、被剔除装饰数、两类空态计数，加角色分布。
 *
 * 为什么用不可变快照：计数在阅读链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param plannedCount 就绪序列累计条目数
 * @param decorativeCount 被筛选剔除的装饰元素数
 * @param emptyCount 空输入态发生次数
 * @param allDecorativeCount 全装饰态发生次数
 * @param byKind 各角色在就绪序列中出现次数的只读快照
 */
data class A11yStats2(
    val plannedCount: Long,
    val decorativeCount: Long,
    val emptyCount: Long,
    val allDecorativeCount: Long,
    val byKind: Map<FocusKind2, Long>,
) {
    companion object {
        /** 空基线：计数归零、角色分布为空，避免下游对 null 快照拆字段。 */
        val Empty: A11yStats2 = A11yStats2(0, 0, 0, 0, emptyMap())
    }
}

/**
 * 可变累加器：规划结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；排序与文案归 [FocusPlanner2] / [FocusSpeech2]。
 */
class A11yStatsRecorder {

    private var planned = 0L
    private var decorative = 0L
    private var empty = 0L
    private var allDecorative = 0L
    private val kindCounts = HashMap<FocusKind2, Long>()

    /** 上报一次规划结果，按三态分别入账。 */
    fun record(order: FocusOrder2) {
        when (order) {
            is FocusOrder2.Ready -> {
                planned += order.items.size
                order.items.forEach { recordElement(it.element.kind) }
            }
            FocusOrder2.EmptyInput -> empty++
            FocusOrder2.AllDecorative -> allDecorative++
        }
    }

    /** 上报被筛选剔除的装饰元素数；装饰不进朗读序，单独累计便于对账。 */
    fun recordDecorative(count: Int) {
        decorative += count
    }

    /** 单独上报一个就绪元素的角色，供角色分布对账。 */
    fun recordElement(kind: FocusKind2) {
        kindCounts[kind] = (kindCounts[kind] ?: 0L) + 1L
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): A11yStats2 =
        A11yStats2(
            plannedCount = planned,
            decorativeCount = decorative,
            emptyCount = empty,
            allDecorativeCount = allDecorative,
            byKind = kindCounts.toMap(),
        )
}
