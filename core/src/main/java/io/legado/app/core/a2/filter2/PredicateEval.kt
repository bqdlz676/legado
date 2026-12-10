package io.legado.app.core.a2.filter2

/**
 * 纯算式条件求值内核：与 / 或 / 非、比较、集合包含、未知字段三态标注。
 *
 * 纯函数、不可变入参出参；不读系统状态、不联网、不做 IO。表达式由上层以 AST 装配，
 * 访问器 [access] 由上层注入，内核不感知记录类型内部结构。三态按 Kleene 逻辑传播。
 */
object PredicateEval2 {

    /** 求值回执三元组：三态 + 非法标记 + 数值钳制标记。 */
    private data class NodeVerdict(
        val state: TriState2,
        val invalid: Boolean,
        val clamped: Boolean,
    )

    /**
     * 对一组记录求值，按真 / 假 / 未知三列分流。
     *
     * @param records 待判定记录序列
     * @param predicate 条件 AST 根节点
     * @param access 字段取值访问器；返回 null 视同字段缺失（未知）
     */
    fun <T> eval(
        records: List<T>,
        predicate: Predicate2,
        access: (T, String) -> FieldValue2?,
    ): EvalOutcome2<T> {
        val matched = mutableListOf<T>()
        val rejected = mutableListOf<T>()
        val unknown = mutableListOf<T>()
        val unknownFields = mutableSetOf<String>()
        val states = mutableMapOf<T, TriState2>()
        var invalid = false
        var clamped = false
        var assumed = false

        for (rec in records) {
            val verdict = evalNode(predicate, rec, access, unknownFields)
            invalid = invalid || verdict.invalid
            clamped = clamped || verdict.clamped
            assumed = assumed || verdict.state == TriState2.UNKNOWN
            states[rec] = verdict.state
            when (verdict.state) {
                TriState2.TRUE -> matched.add(rec)
                TriState2.FALSE -> rejected.add(rec)
                TriState2.UNKNOWN -> unknown.add(rec)
            }
        }

        val mark = when {
            invalid -> FilterMark2.INVALID
            clamped -> FilterMark2.CLAMPED
            assumed -> FilterMark2.ASSUMED
            else -> FilterMark2.PLAIN
        }
        return EvalOutcome2(
            matched = matched,
            rejected = rejected,
            unknown = unknown,
            unknownFields = unknownFields.toSet(),
            states = states,
            mark = mark,
        )
    }

    private fun <T> evalNode(
        node: Predicate2,
        rec: T,
        access: (T, String) -> FieldValue2?,
        unknownFields: MutableSet<String>,
    ): NodeVerdict = when (node) {
        is Predicate2.Leaf2 -> {
            if (node.field.isBlank()) return NodeVerdict(TriState2.UNKNOWN, invalid = true, clamped = false)
            val rawActual = access(rec, node.field) ?: FieldValue2.Missing2
            if (rawActual is FieldValue2.Missing2) {
                unknownFields.add(node.field)
                return NodeVerdict(TriState2.UNKNOWN, invalid = false, clamped = false)
            }
            val (actual, actualClamped) = normalize(rawActual)
            val (operand, operandClamped) = normalize(node.operand)
            NodeVerdict(
                state = compare(actual, node.op, operand),
                invalid = false,
                clamped = actualClamped || operandClamped,
            )
        }

        is Predicate2.In2 -> {
            if (node.field.isBlank()) return NodeVerdict(TriState2.UNKNOWN, invalid = true, clamped = false)
            val rawActual = access(rec, node.field) ?: FieldValue2.Missing2
            if (rawActual is FieldValue2.Missing2) {
                unknownFields.add(node.field)
                return NodeVerdict(TriState2.UNKNOWN, invalid = false, clamped = false)
            }
            val actual = normalize(rawActual).first
            val hit = node.options.any { sameValue(actual, normalize(it).first) }
            NodeVerdict(if (hit) TriState2.TRUE else TriState2.FALSE, invalid = false, clamped = false)
        }

        is Predicate2.And2 -> {
            val left = evalNode(node.left, rec, access, unknownFields)
            val right = evalNode(node.right, rec, access, unknownFields)
            NodeVerdict(and(left.state, right.state), left.invalid || right.invalid, left.clamped || right.clamped)
        }

        is Predicate2.Or2 -> {
            val left = evalNode(node.left, rec, access, unknownFields)
            val right = evalNode(node.right, rec, access, unknownFields)
            NodeVerdict(or(left.state, right.state), left.invalid || right.invalid, left.clamped || right.clamped)
        }

        is Predicate2.Not2 -> {
            val child = evalNode(node.child, rec, access, unknownFields)
            NodeVerdict(not(child.state), child.invalid, child.clamped)
        }
    }

    /** 数值归一：NaN / 无穷钳到 0.0；其余取值原样返回。 */
    private fun normalize(value: FieldValue2): Pair<FieldValue2, Boolean> = when (value) {
        is FieldValue2.Num2 -> {
            if (!value.raw.isFinite() || value.raw.isNaN()) {
                FieldValue2.Num2(0.0) to true
            } else {
                value to false
            }
        }
        else -> value to false
    }

    private fun compare(actual: FieldValue2, op: CompareOp2, operand: FieldValue2): TriState2 {
        if (actual is FieldValue2.Missing2 || operand is FieldValue2.Missing2) return TriState2.UNKNOWN
        return when (op) {
            CompareOp2.EQ -> bool(sameValue(actual, operand))
            CompareOp2.NE -> bool(!sameValue(actual, operand))
            CompareOp2.LT, CompareOp2.LE, CompareOp2.GT, CompareOp2.GE -> relational(actual, operand, op)
            CompareOp2.CONTAINS -> contains(actual, operand)
        }
    }

    /** 同值判定：族不同即不等；同族按取值比。 */
    private fun sameValue(a: FieldValue2, b: FieldValue2): Boolean = when (a) {
        is FieldValue2.Text2 -> b is FieldValue2.Text2 && a.raw == b.raw
        is FieldValue2.Num2 -> b is FieldValue2.Num2 && a.raw == b.raw
        is FieldValue2.Bool2 -> b is FieldValue2.Bool2 && a.raw == b.raw
        FieldValue2.Missing2 -> b is FieldValue2.Missing2
    }

    /** 大小关系：同族可比；跨族或类型不合判未知，不强行排序。 */
    private fun relational(a: FieldValue2, b: FieldValue2, op: CompareOp2): TriState2 {
        val cmp = when {
            a is FieldValue2.Num2 && b is FieldValue2.Num2 -> a.raw.compareTo(b.raw)
            a is FieldValue2.Text2 && b is FieldValue2.Text2 -> a.raw.compareTo(b.raw)
            else -> return TriState2.UNKNOWN
        }
        val result = when (op) {
            CompareOp2.LT -> cmp < 0
            CompareOp2.LE -> cmp <= 0
            CompareOp2.GT -> cmp > 0
            CompareOp2.GE -> cmp >= 0
            else -> false
        }
        return bool(result)
    }

    /** 文本包含：仅文本族参与；其余族判未知。 */
    private fun contains(a: FieldValue2, b: FieldValue2): TriState2 {
        if (a is FieldValue2.Text2 && b is FieldValue2.Text2) return bool(a.raw.contains(b.raw))
        return TriState2.UNKNOWN
    }

    private fun bool(value: Boolean): TriState2 = if (value) TriState2.TRUE else TriState2.FALSE

    /** Kleene 与：一侧假即假，两侧真才真，其余未知。 */
    private fun and(a: TriState2, b: TriState2): TriState2 = when {
        a == TriState2.FALSE || b == TriState2.FALSE -> TriState2.FALSE
        a == TriState2.TRUE && b == TriState2.TRUE -> TriState2.TRUE
        else -> TriState2.UNKNOWN
    }

    /** Kleene 或：一侧真即真，两侧假才假，其余未知。 */
    private fun or(a: TriState2, b: TriState2): TriState2 = when {
        a == TriState2.TRUE || b == TriState2.TRUE -> TriState2.TRUE
        a == TriState2.FALSE && b == TriState2.FALSE -> TriState2.FALSE
        else -> TriState2.UNKNOWN
    }

    /** 非：真假互换，未知保持未知。 */
    private fun not(a: TriState2): TriState2 = when (a) {
        TriState2.TRUE -> TriState2.FALSE
        TriState2.FALSE -> TriState2.TRUE
        TriState2.UNKNOWN -> TriState2.UNKNOWN
    }
}
