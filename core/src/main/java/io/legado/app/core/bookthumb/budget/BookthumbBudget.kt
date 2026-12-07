package io.legado.app.core.bookthumb.budget

/**
 * 书签缩略·预算截断门面：按字符预算截断，超预算末字省略号，预算为 0 回空态。
 *
 * 为什么归 core：「留几个字、哪里断、加不加省略号」是纯文本规则判定；本件不读
 * 时钟、不读网络、不写库表，可在纯 JVM 下单测。纯度闸：不 import android /
 * androidx / java.io / java.time / coroutines / 日志 / 随机 / 系统钟。
 *
 * 〔口径冻结〕
 * - 原文为空：落 [BudgetResult.EmptySource]，不出空串成品。
 * - 预算 ≤ 0：落 [BudgetResult.EmptyBudget] 空态；负值同时留痕，不按零槽位截断。
 * - 原文未超预算原样返回；超预算截断后末位补单字符省略号，成品长度恒 ≤ 预算槽位。
 * - 本件无时间口径：不注入 nowMs，也不读系统钟；同输入两次结论逐位一致。
 */
object BookthumbBudget {

    /**
     * 截断主入口：原文 + 字符预算，出封闭结论。
     *
     * 分支顺序：准入校验 → 预算 ≤0 空态闸 → 裁切器；纯函数，不就地改动入参。
     *
     * @param source 待截原文；空串走 [BudgetResult.EmptySource]。
     * @param budget 字符预算；0 或负值走 [BudgetResult.EmptyBudget]。
     */
    fun truncate(source: String, budget: Int): BudgetResult {
        // 准入闸：空原文 / 负预算的非法原因集中在校验件判定，门面按类型分流封闭结论。
        val invalid = BudgetValidator.validate(source, budget)
        if (invalid != null) {
            return if (source.isEmpty()) {
                BudgetResult.EmptySource(invalid)
            } else {
                BudgetResult.EmptyBudget(invalid)
            }
        }
        // 预算为空态：0 表示不产出可见缩略；负值已在校验件留痕，这里一并兜底。
        if (budget == 0) {
            return BudgetResult.EmptyBudget("预算为 0：不产出可见缩略。")
        }
        return BudgetCutter.cut(source, budget)
    }
}
