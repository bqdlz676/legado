package io.legado.app.core.data.budget

/**
 * 给上层的一句话裁决结论：某域能否常驻；不能常驻时缺多少字节、被谁挤掉。
 *
 * 为什么单独成缝：[BudgetPlanner] 出的是结构化档位表，体检页 / 降级日志 / 加载提示需要一句
 * 可直接展示的人话；文案集中在此，档位策略改了文案不漏改（与
 * [io.legado.app.core.pack.PackTier.eligibilityReason] 同口径：策略与原因一一对应，散到
 * Planner 里会出现「策略改了文案漏改」的双轨）。
 */
object BudgetVerdict {

    /**
     * 该域是否常驻。未登记或未进常驻档均返回 false，调用方不依赖异常分支。
     */
    fun canResident(plan: Plan, domainId: String): Boolean =
        plan.entryOf(domainId)?.tier == ResidentTier.RESIDENT

    /**
     * 不能常驻时给一句原因：常驻差多少字节、被哪些先装入常驻的域挤掉、索引档落点。
     *
     * @return 已常驻或未登记返回 null；否则返回可直接展示的原因短句
     */
    fun whyNot(plan: Plan, domainId: String): String? {
        val entry = plan.entryOf(domainId) ?: return null
        if (entry.tier == ResidentTier.RESIDENT) return null

        val residentPart = when {
            entry.residentShortfallBytes > 0L ->
                "常驻名额尚缺 ${entry.residentShortfallBytes} 字节"
            else -> "本域未申请常驻"
        }
        val blocker = if (entry.blockedBy.isEmpty()) {
            "无更高优先域先占名额"
        } else {
            entry.blockedBy.joinToString("、")
        }
        val indexPart = when (entry.tier) {
            ResidentTier.INDEX_ONLY -> "索引档已装入"
            ResidentTier.ON_DEMAND ->
                "索引档亦尚缺 ${entry.indexShortfallBytes} 字节，落按需加载"
            ResidentTier.RESIDENT -> ""
        }
        return "$residentPart；被先装入常驻的域挤掉：$blocker；$indexPart"
    }
}
