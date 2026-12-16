package io.legado.app.core.text.layout.arbiter

/**
 * 反复检测与强制收口：同一冲突集出现两次即判震荡，避免「回拉一行推下图、图下推又拉回」
 * 的死循环。
 *
 * 〔口径〕签名只看冲突集规则 id，不看需求数值；两轮只要规则集合相同就算复现。
 * 强制收口只保一名最高优先级规则，其余全部让步；收口后不再二次仲裁，防止来回摆动。
 */
object Convergence {

    /**
     * 震荡签名记录表：逐趟登记已见过的冲突签名。
     * 每次仲裁用独立实例，不在多次仲裁之间串记，避免跨页误判复现。
     */
    class Recorder {
        private val seen = mutableSetOf<String>()

        /** 记录一次冲突签名；返回 true 表示该冲突集此前已出现过（震荡复现）。 */
        fun observe(conflict: Conflict): Boolean {
            val sig = conflict.signature
            if (seen.contains(sig)) return true
            seen.add(sig)
            return false
        }
    }

    /**
     * 强制收口：保留最高优先级规则（同 priority 取 cost 大者），其余全部让步。
     *
     * @return 保住的规则与让步规则列表；冲突集为空时返回 null，由调用方兜底。
     */
    fun resolveForced(conflict: Conflict): Pair<Rule, List<Rule>>? {
        val ordered = rank(conflict.competing)
        val winner = ordered.firstOrNull() ?: return null
        return winner to ordered.drop(1)
    }

    /** 排序口径：priority 降序，同 priority 按 cost 降序（代价大者先保）。 */
    internal fun rank(rules: List<Rule>): List<Rule> =
        rules.sortedWith(
            compareByDescending<Rule> { it.priority }
                .thenByDescending { it.cost },
        )
}
