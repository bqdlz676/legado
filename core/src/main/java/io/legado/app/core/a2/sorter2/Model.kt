package io.legado.app.core.a2.sorter2

/**
 * 排序方向：升序 / 降序。方向只作用于“两边都有值”的比较；空值位次由 [NullPlacement2] 独立钉死。
 */
enum class SortDirection2 { ASC, DESC }

/**
 * 空值位次：空键恒落在首段或末段，不随升降序翻转。
 *
 * 为什么与方向解耦：空值落首 / 落末与升降序是两套正交口径，混在一起会出现降序时
 * 空值跑到另一端的抖动；位次必须在取值落位时就钉死，与方向各管一段。
 */
enum class NullPlacement2 { FIRST, LAST }

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 全部键正常比较，无空值、无推定、无钳制、无非法。
 * - [ASSUMED] 有空键按默认位次推定落位；比较结论带推定色彩，上层可降权展示，不当强结论。
 * - [CLAMPED] 数值键为 NaN / 无穷，钳到 0.0 后再参与比较。
 * - [INVALID] 排序规格为空；结果保持原始次序，不参与正式排序展示。
 */
enum class SortMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 排序取值密封族：文本 / 数值 / 空键。
 *
 * 为什么收成密封族：文本序与数值序是两套不可互比的全序，混比必须先分族；族标签在
 * 取值落库时就钉死，比较期不再反射猜类型。
 */
sealed class SortKeyValue2 {

    /** 文本取值；空白串仍是有效文本，空键只能用 [Missing2]。 */
    data class Text2(val raw: String) : SortKeyValue2()

    /** 数值取值；归一到 Double 比较，避免整数与浮点互比时抖动。 */
    data class Num2(val raw: Double) : SortKeyValue2()

    /** 空键：未归类、未填或缺字段的占位。 */
    object Missing2 : SortKeyValue2()

    /** 类型族标签：列内是否混用就靠它判定。 */
    enum class Family { NUMERIC, TEXT, ABSENT }

    val family: Family
        get() = when (this) {
            is Text2 -> Family.TEXT
            is Num2 -> Family.NUMERIC
            Missing2 -> Family.ABSENT
        }

    /** 空键判定。 */
    fun isMissing(): Boolean = this is Missing2
}

/**
 * 单键规格：抽取器 + 方向 + 空值位次。
 *
 * @param direction 本键升降序，只作用于两边都有值的比较
 * @param nulls 空键落首 / 落末，不随方向翻转
 * @param extract 从记录取键；空键返回 [SortKeyValue2.Missing2]
 */
data class SortKeySpec2<T>(
    val direction: SortDirection2,
    val nulls: NullPlacement2,
    val extract: (T) -> SortKeyValue2,
)

/**
 * 排序回执：有序序列 + 对账计数 + 三态标记。
 *
 * @param ordered 排序后的记录序列（稳定并列保持入参相对次序）
 * @param keyCount 参与比较的键规格数
 * @param missingCount 含至少一个空键的记录数
 * @param tieCount 与前一条全键并列的记录数（稳定并列对数）
 * @param mark 三态标记，取全样本最坏态
 */
data class SortOutcome2<T>(
    val ordered: List<T>,
    val keyCount: Int,
    val missingCount: Int,
    val tieCount: Int,
    val mark: SortMark2,
)
