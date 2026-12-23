package io.legado.app.core.bookthumb.budget

/**
 * 预算裁切器：按字符预算截断，超预算末位补省略号；成品长度恒不超预算槽位。
 *
 * 为什么独立成件：截断与省略号装配是纯字符串变换，与准入校验解耦；本件可单独
 * 断言「未超原样、超预算省略号、槽位核算」三类结果。纯函数，不读时钟 / 随机。
 */
internal object BudgetCutter {

    /** 省略号取单字符 U+2026：占 1 个成品槽位，避免三点「...」占 3 槽挤掉正文。 */
    private const val ELLIPSIS: String = "…"

    /**
     * 算截断结果。
     *
     * 口径：成品按 Char 计数（CJK 常见字符均为单 Char；代理对 emoji 不在本包展开处理）。
     * 未超预算原样返回；超预算时保留 budget - 1 个字符，末位槽位让给省略号；
     * budget 为 1 时正文槽位为 0，成品即单个省略号。不按词回退：中文无词边界概念，
     * 末字截断不整词回退，保证成品长度确定。
     *
     * @param source 非空原文（空态由门面件先行拦截）。
     * @param budget 非负字符预算（负值由校验件先行拦截）。
     */
    fun cut(source: String, budget: Int): BudgetResult {
        // 未超预算：原文完整保留，不加省略号，被截数为 0。
        if (source.length <= budget) {
            return BudgetResult.Fitted(
                BudgetRow(
                    original = source,
                    budget = budget,
                    output = source,
                    droppedCount = 0,
                    ellipsized = false,
                ),
            )
        }

        // 超预算：正文槽位 = 预算 - 1（末槽给省略号）；槽位不为负，budget=1 时退化为 0。
        val keep = (budget - 1).coerceAtLeast(0)
        val output = source.take(keep) + ELLIPSIS
        val dropped = source.length - keep
        return BudgetResult.Ellipsized(
            BudgetRow(
                original = source,
                budget = budget,
                output = output,
                droppedCount = dropped,
                ellipsized = true,
            ),
        )
    }
}
