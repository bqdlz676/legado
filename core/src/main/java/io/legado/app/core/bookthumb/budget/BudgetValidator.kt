package io.legado.app.core.bookthumb.budget

/**
 * 预算准入校验：原文是否为空、预算是否为负。
 *
 * 为什么独立成件：准入口径单列后门面与裁切器共用同一判定，避免两处各写一遍导致
 * 口径漂移。预算为 0 不算非法，走门面件的空态分支；本件只拦「空原文」与「负预算」。
 * 纯校验，不产生成品。
 */
internal object BudgetValidator {

    /**
     * 校验入参；返回非法原因字符串，合法返 null。
     *
     * 判定顺序固定：先原文空（空原文无任何可截内容），再预算为负（负值无槽位语义）；
     * 顺序写死是为了同输入两次命中同一原因，便于回源留痕。
     *
     * @param source 待截原文。
     * @param budget 字符预算。
     */
    fun validate(source: String, budget: Int): String? {
        if (source.isEmpty()) return "原文为空：无字符可截断。"
        if (budget < 0) return "预算为负：$budget，无槽位语义。"
        return null
    }
}
