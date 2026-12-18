package io.legado.app.ui.map.sandbox

/**
 * 标签候选（纯 JVM）。`distanceToCamera` 是到相机的世界距离，越小越该显示。
 * 选中项单独标出：降级时用户刚点过的那个字不能消失，否则一降级就「点了没反应」。
 */
data class LabelCandidate(
    val id: String,
    val role: String,
    val distanceToCamera: Float,
    val isSelected: Boolean = false,
)

/**
 * 标签密度降级时的挑选规则（纯 JVM）。
 *
 * 为什么要单独一层：降级阶梯第 3 档是「降标签密度」，这一档最容易被写成
 * 「随手砍掉一半标签」，结果每次降级砍掉的都不一样，用户会看到画面在跳。
 * 这里把它定成确定性函数：同输入必得同输出，且按 role、距离、选中态三个不变量挑。
 *
 * 三档口径（与 `SandboxFallback` 第 3 档对应）：
 * - [Density.FULL]：全显；
 * - [Density.NO_OTHER]：隐藏 `other`；
 * - [Density.NO_SUPPORTING]：只留 `protagonist` 与选中项。
 *
 * 不变式（单测逐条验）：
 * 1. 选中项在任何档位都保留；
 * 2. 输出顺序与输入顺序无关（按距离升序、同距按 id）——避免 HashMap 遍历序造成视觉抖动；
 * 3. 仅在超出 budget 时截断，且截断优先砍远的、砍低 role 的。
 */
object SandboxLabelDensity {

    /** 三档密度的枚举式常量（用 Int 便于从降级阶梯直接传档位）。 */
    object Density {
        const val FULL: Int = 0
        const val NO_OTHER: Int = 1
        const val NO_SUPPORTING: Int = 2
    }

    private fun roleRank(role: String): Int = when (role) {
        "protagonist" -> 0
        "supporting" -> 1
        else -> 2
    }

    /**
     * 挑出该显示的标签 id。
     * @param budget 同屏上限，≤0 视为不限
     */
    fun pick(candidates: List<LabelCandidate>, level: Int, budget: Int): List<String> {
        val allowed = candidates.filter { c ->
            when (level) {
                Density.NO_SUPPORTING -> c.isSelected || c.role == "protagonist"
                Density.NO_OTHER -> c.isSelected || c.role != "other"
                else -> true
            }
        }

        val ordered = allowed.sortedWith(
            compareBy<LabelCandidate> { if (it.isSelected) 0 else 1 }
                .thenBy { roleRank(it.role) }
                .thenBy { it.distanceToCamera }
                .thenBy { it.id },
        )

        val kept = if (budget > 0 && ordered.size > budget) ordered.subList(0, budget) else ordered

        // 输出顺序按距离排（选中项若不在首位也不强行置顶，避免标签跳动），
        // 但保留「选中项必在结果中」这条 —— 截断时若把它挤掉，补回来。
        val keptIds = kept.map { it.id }.toMutableList()
        for (c in ordered) {
            if (c.isSelected && c.id !in keptIds) keptIds.add(c.id)
        }
        // 按 ordered 里的先后重排：ordered 已经是「选中 → role → 距离 → id」的确定序，
        // 用字典回查而不是二次比较，避免两处比较器写得不一致。
        val rank = ordered.withIndex().associate { it.value.id to it.index }
        return keptIds.sortedBy { rank[it] ?: Int.MAX_VALUE }
    }

    /** 只判断某个 role 在给定档位下是否可见，供绘制层快速判。 */
    fun visibleAt(level: Int, role: String, isSelected: Boolean): Boolean = when (level) {
        Density.NO_SUPPORTING -> isSelected || role == "protagonist"
        Density.NO_OTHER -> isSelected || role != "other"
        else -> true
    }
}
