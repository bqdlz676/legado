package io.legado.app.core.a2.filter2

/**
 * 三态求值：真 / 假 / 未知。
 *
 * 未知来自字段缺失、取值族不可比或比较运算无定义；三态按 Kleene 逻辑传播，
 * 未知不替上层猜真或假，匹配 / 剔除两侧都不进，单列待复核。
 */
enum class TriState2 { TRUE, FALSE, UNKNOWN }

/**
 * 条件取值密封族：文本 / 数值 / 布尔 / 缺失。
 * 族标签在取值落库时钉死，比较期不再反射猜类型。
 */
sealed class FieldValue2 {

    data class Text2(val raw: String) : FieldValue2()
    data class Num2(val raw: Double) : FieldValue2()
    data class Bool2(val raw: Boolean) : FieldValue2()
    object Missing2 : FieldValue2()
}

/** 比较运算：相等 / 不等 / 大小关系 / 文本包含。 */
enum class CompareOp2 { EQ, NE, LT, LE, GT, GE, CONTAINS }

/**
 * 条件表达式 AST 密封族：叶子比较、集合包含、与 / 或 / 非。
 * 纯数据结构，求值归 [PredicateEval2]；不持有回调之外的可变状态。
 */
sealed class Predicate2 {

    /** 叶子：字段与操作数按 [op] 比较。 */
    data class Leaf2(
        val field: String,
        val op: CompareOp2,
        val operand: FieldValue2,
    ) : Predicate2()

    /** 集合包含：字段取值命中 [options] 任一即真。 */
    data class In2(
        val field: String,
        val options: List<FieldValue2>,
    ) : Predicate2()

    data class And2(val left: Predicate2, val right: Predicate2) : Predicate2()
    data class Or2(val left: Predicate2, val right: Predicate2) : Predicate2()
    data class Not2(val child: Predicate2) : Predicate2()
}

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 全部记录求值落真 / 假，无未知、无钳制、无非法。
 * - [ASSUMED] 存在未知字段或不可比取值；结论带推定色彩，待上层复核。
 * - [CLAMPED] 数值操作数为 NaN / 无穷，钳到 0.0 后再比。
 * - [INVALID] 表达式叶子字段名为空；非法表达式不产出正式匹配结论。
 */
enum class FilterMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 求值回执：真 / 假 / 未知三列分流 + 未知字段集 + 逐记录状态 + 三态标记。
 *
 * @param matched 求值为 TRUE 的记录
 * @param rejected 求值为 FALSE 的记录
 * @param unknown 求值为 UNKNOWN 的记录，不进匹配也不进剔除
 * @param unknownFields 访问器取不到值的字段名集合，供回源复核
 * @param states 逐记录三态映射，供上层按状态分流展示
 * @param mark 三态标记，取全样本最坏态
 */
data class EvalOutcome2<T>(
    val matched: List<T>,
    val rejected: List<T>,
    val unknown: List<T>,
    val unknownFields: Set<String>,
    val states: Map<T, TriState2>,
    val mark: FilterMark2,
)
