package io.legado.app.core.a2.filter2

/**
 * 条件求值画像只读快照：求值轮次 + 三列分流计数 + AST 节点计数 + 三态分桶计数。
 *
 * @param rounds 求值轮次
 * @param recordCount 累计参与求值的记录条数
 * @param matchedCount 累计判真条数
 * @param rejectedCount 累计判假条数
 * @param unknownCount 累计未知条数
 * @param leafCount 累计叶子节点数（含集合包含节点）
 * @param andCount 累计与节点数
 * @param orCount 累计或节点数
 * @param notCount 累计非节点数
 * @param assumedCount 推定态回执数
 * @param clampedCount 钳制态回执数
 * @param invalidCount 非法态回执数
 */
data class FilterStats2(
    val rounds: Int,
    val recordCount: Int,
    val matchedCount: Int,
    val rejectedCount: Int,
    val unknownCount: Int,
    val leafCount: Int,
    val andCount: Int,
    val orCount: Int,
    val notCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: FilterStats2 = FilterStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** AST 节点计数器：遍历时就地累加，不跨轮复用。 */
private class AstCounter(
    var leaf: Int = 0,
    var and: Int = 0,
    var or: Int = 0,
    var not: Int = 0,
)

/**
 * 可变累加器：求值回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；三态传播与比较归 [PredicateEval2]。
 */
class FilterStats2Recorder {

    private var rounds = 0
    private var records = 0
    private var matched = 0
    private var rejected = 0
    private var unknown = 0
    private var leaf = 0
    private var and = 0
    private var or = 0
    private var not = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次求值回执；AST 节点数随表达式一并入账。 */
    fun record(outcome: EvalOutcome2<*>, predicate: Predicate2) {
        rounds += 1
        records += outcome.matched.size + outcome.rejected.size + outcome.unknown.size
        matched += outcome.matched.size
        rejected += outcome.rejected.size
        unknown += outcome.unknown.size

        val counter = AstCounter()
        walk(predicate, counter)
        leaf += counter.leaf
        and += counter.and
        or += counter.or
        not += counter.not

        when (outcome.mark) {
            FilterMark2.PLAIN -> Unit
            FilterMark2.ASSUMED -> assumed += 1
            FilterMark2.CLAMPED -> clamped += 1
            FilterMark2.INVALID -> invalid += 1
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): FilterStats2 = FilterStats2(
        rounds = rounds,
        recordCount = records,
        matchedCount = matched,
        rejectedCount = rejected,
        unknownCount = unknown,
        leafCount = leaf,
        andCount = and,
        orCount = or,
        notCount = not,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )

    private fun walk(node: Predicate2, counter: AstCounter) {
        when (node) {
            is Predicate2.Leaf2 -> counter.leaf += 1
            is Predicate2.In2 -> counter.leaf += 1
            is Predicate2.And2 -> {
                counter.and += 1
                walk(node.left, counter)
                walk(node.right, counter)
            }
            is Predicate2.Or2 -> {
                counter.or += 1
                walk(node.left, counter)
                walk(node.right, counter)
            }
            is Predicate2.Not2 -> {
                counter.not += 1
                walk(node.child, counter)
            }
        }
    }
}
