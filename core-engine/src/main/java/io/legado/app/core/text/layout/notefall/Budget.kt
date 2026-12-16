package io.legado.app.core.text.layout.notefall

/**
 * 进页脚预算的注条目：注文行数由上层按版心宽排好注入，本层只做预算分配。
 *
 * @property id 注条目回查键；本层不改写、不去重，同注多处引用归索引层。
 * @property footLines 该注在页脚口径下需占行；负值按 0 兜底，不静默放大预算占用。
 */
data class BudgetNote(
    val id: String,
    val footLines: Int,
)

/**
 * 预算分配后的单注落位回执。
 *
 * @property tier 落位档：预算内 [Tier.FOOT]，超预算 [Tier.ENDNOTE]。
 * @property overflowed 页脚预算装不下，推到章末；不许反过来挤掉正文行。
 * @property invalid 预算口径不可信（≤0），全部按章末兜底。
 */
data class BudgetedNote(
    val id: String,
    val tier: Tier,
    val overflowed: Boolean,
    val invalid: Boolean,
)

/**
 * 一页脚注预算分配结果。
 *
 * @property notes 逐条落位回执，顺序与入参一致。
 * @property empty 注表为空。
 * @property invalid 预算 ≤0，无合法页脚预算可用。
 * @property footCount 落在页脚的注数。
 * @property endnoteCount 推到章末的注数（含 overflowed 与 invalid 兜底）。
 */
data class BudgetPlan(
    val notes: List<BudgetedNote>,
    val empty: Boolean,
    val invalid: Boolean,
    val footCount: Int,
    val endnoteCount: Int,
)

/**
 * 页脚行预算分配：逐条按 FOOT 档累加行数，装不下的整注推章末。
 *
 * 为什么整注推、不切注文：页脚行是正文让出的版面，超预算再切注文会二次挤压正文；
 * 宁把整注顺延章末，也不把注文劈成两截。溢出注不回占已分配的页脚预算。
 */
class Budget {

    /**
     * 分配一页脚注行预算。
     *
     * @param notes 注条目列表；空表标 [BudgetPlan.empty]。
     * @param perPageFootLines 本页脚注区可用行；≤0 判 invalid，全部走章末。
     */
    fun budget(notes: List<BudgetNote>, perPageFootLines: Int): BudgetPlan {
        if (notes.isEmpty()) {
            return BudgetPlan(emptyList(), empty = true, invalid = false, footCount = 0, endnoteCount = 0)
        }

        if (perPageFootLines <= 0) {
            val all = notes.map { BudgetedNote(it.id, Tier.ENDNOTE, overflowed = false, invalid = true) }
            return BudgetPlan(all, empty = false, invalid = true, footCount = 0, endnoteCount = all.size)
        }

        var used = 0
        val planned = notes.map { entry ->
            val lines = entry.footLines.coerceAtLeast(0)
            if (used + lines <= perPageFootLines) {
                used += lines
                BudgetedNote(entry.id, Tier.FOOT, overflowed = false, invalid = false)
            } else {
                BudgetedNote(entry.id, Tier.ENDNOTE, overflowed = true, invalid = false)
            }
        }

        val footCount = planned.count { it.tier == Tier.FOOT }
        return BudgetPlan(
            notes = planned,
            empty = false,
            invalid = false,
            footCount = footCount,
            endnoteCount = planned.size - footCount,
        )
    }
}
