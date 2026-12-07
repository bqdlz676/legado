package io.legado.app.core.bookthumb.budget

/**
 * 书签缩略·预算截断（budget）子包纯数据模型：截断结果行与封闭结论。
 *
 * 为什么单列模型件：模型只承载不可变值，不含分支逻辑；与校验 / 裁切 / 门面分件后，
 * 单测可直接构造模型断言。本包类型 FQN 落在 `core.bookthumb.budget` 下，与既有
 * `core.cache.budget.*`（缓存容量预算）近名隔离：本包管缩略文本字符数，不管缓存份额。
 */

/**
 * 一条预算截断结果：原文、预算槽位、成品、被截掉字符数与是否加了省略号。
 *
 * @param original 入参原文，原样留痕。
 * @param budget 入参字符预算（成品槽位上限）。
 * @param output 截断成品；未超预算为原文，超预算为「前 N 字符 + 省略号」。
 * @param droppedCount 被截掉的尾部字符数；未超预算为 0。
 * @param ellipsized 是否因超预算追加省略号；未超预算为 false。
 */
data class BudgetRow(
    val original: String,
    val budget: Int,
    val output: String,
    val droppedCount: Int,
    val ellipsized: Boolean,
)

/**
 * 预算截断封闭结论：未超预算 / 超预算加省略号 / 预算为空态 / 原文为空，四态互斥，
 * 禁 `null` 兜底。
 */
sealed interface BudgetResult {

    /** 原文未超预算：成品即原文，未加省略号。 */
    data class Fitted(val row: BudgetRow) : BudgetResult

    /** 原文超预算：成品截断后追加省略号。 */
    data class Ellipsized(val row: BudgetRow) : BudgetResult

    /** 预算为 0 或负：不产出任何可见缩略；属合法空态，不抛异常。 */
    data class EmptyBudget(val reason: String) : BudgetResult

    /** 原文为空：无字符可截；不按空串成品回执。 */
    data class EmptySource(val reason: String) : BudgetResult
}
