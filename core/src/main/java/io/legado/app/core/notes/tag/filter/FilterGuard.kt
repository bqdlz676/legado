package io.legado.app.core.notes.tag.filter

/**
 * 表达式护栏校验结果。
 *
 * @property accepted 是否放行；超深拒算时为 false。
 * @property reason 拒算原因；放行时为 null。空表达式另有 [isEmpty] 口径，不算拒算。
 */
data class GuardResult(
    val accepted: Boolean,
    val reason: String?,
) {

    /** 是否被拒：未放行且带原因。 */
    val rejected: Boolean get() = !accepted && reason != null
}

/**
 * 表达式深度上限与空表达式兜底。
 *
 * 〔为何限深〕嵌套与 / 或 / 非过深会让求值指数膨胀，也难以上层读懂；超深直接拒算并
 * 给原因，不在求值时才栈溢出。空表达式（全通过节点、空与 / 空或）视为全通过，
 * 不拒算、不当假。
 */
object FilterGuard {

    /** 默认最大嵌套深度；叶节点计 1 层。 */
    const val MAX_DEPTH: Int = 8

    /** 校验深度是否在 [maxDepth] 内；超深拒算并回原因。 */
    fun check(expr: FilterExpr, maxDepth: Int = MAX_DEPTH): GuardResult {
        val depth = depth(expr)
        return if (depth > maxDepth) {
            GuardResult(accepted = false, reason = "表达式深度 $depth 超过上限 $maxDepth")
        } else {
            GuardResult(accepted = true, reason = null)
        }
    }

    /**
     * 是否空表达式：全通过节点，或不含子节点的与 / 或。空表达式按全通过处理。
     */
    fun isEmpty(expr: FilterExpr): Boolean = when (expr) {
        FilterExpr.PassAll -> true
        is FilterExpr.And -> expr.children.isEmpty()
        is FilterExpr.Or -> expr.children.isEmpty()
        is FilterExpr.Not -> false
        is FilterExpr.TagMatch -> expr.tag.isBlank()
    }

    /** 表达式嵌套深度：叶节点 1，组合节点 1 加最深子节点。 */
    fun depth(expr: FilterExpr): Int = when (expr) {
        FilterExpr.PassAll -> 1
        is FilterExpr.TagMatch -> 1
        is FilterExpr.Not -> 1 + depth(expr.child)
        is FilterExpr.And -> 1 + (expr.children.maxOfOrNull { depth(it) } ?: 0)
        is FilterExpr.Or -> 1 + (expr.children.maxOfOrNull { depth(it) } ?: 0)
    }
}
