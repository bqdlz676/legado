package io.legado.app.core.notes.tag.filter

/**
 * 筛选表达式：按标签做与 / 或 / 非组合的不可变树。
 *
 * 〔不可变〕所有节点都是 data class / 对象，构造后不改写；深度与求值都只读树，
 * 避免上层在求值途中改子节点导致同一批笔记两次结果不一致。
 */
sealed interface FilterExpr {

    /** 单标签匹配叶节点；标签名在求值时按归并键比对。 */
    data class TagMatch(val tag: String) : FilterExpr

    /** 与组合：所有子节点都成立才成立。 */
    data class And(val children: List<FilterExpr>) : FilterExpr

    /** 或组合：任一子节点成立即成立。 */
    data class Or(val children: List<FilterExpr>) : FilterExpr

    /** 非组合：翻转子节点结果。 */
    data class Not(val child: FilterExpr) : FilterExpr

    /** 全通过节点：空表达式归到这里，求值时不挑标签。 */
    object PassAll : FilterExpr
}
