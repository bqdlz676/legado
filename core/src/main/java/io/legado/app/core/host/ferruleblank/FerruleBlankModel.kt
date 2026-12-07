package io.legado.app.core.host.ferruleblank

// 六种兜底模型：空杖身、零杖径、负杖长、参数全 NaN、极巨（超上限）、极微（低于下限）。
// 设计原则：任何异常输入都返回一个确定的恢复对象，禁止 null、禁止抛异常；
// 可修复的越界值钳到限值，缺失或非法值回落到工艺默认杖，恢复值始终落在限值区间内。
// 为什么在本层兜底：上游解析/网络缓存可能缺字段或传脏数据，形制计算层不该被空值打断，
// 先在此换成保守默认杖，再交给后续工序标注“兜底件”。

/** 限值与默认杖参数：默认杖取常见成年手杖规格，作为所有缺失场景的公共回落值。 */
object FerruleBlankLimits {
    const val MIN_LENGTH_M = 0.20
    const val MAX_LENGTH_M = 2.00
    const val MIN_DIAMETER_M = 0.008
    const val MAX_DIAMETER_M = 0.060
    const val MIN_MODULUS_GPA = 1.0
    const val MAX_MODULUS_GPA = 200.0
    // 默认杖长（米）：0.90 m 为成年手杖常用握杖高度区间。
    const val FALLBACK_LENGTH_M = 0.90
    // 默认杖径（米）：24 mm 握持舒适径。
    const val FALLBACK_DIAMETER_M = 0.024
    // 默认模量（GPa）：中等硬木量级，偏保守取值。
    const val FALLBACK_MODULUS_GPA = 10.0
}

/** 兜底输入：三项均可空，null 表示该字段在上游缺失。 */
data class FerruleBlankInput(
    val lengthM: Double?,
    val diameterM: Double?,
    val modulusGpa: Double?
)

/** 兜底输出：恢复值为可直接进下游计算的确定数值；fallback 标记是否经过兜底替换；
 *  policyNote 记录本案例的处置口径（替换了什么、保留了什么），供工艺注记落档。 */
data class FerruleBlankResult(
    val caseCode: String,
    val caseName: String,
    val recoveredLengthM: Double,
    val recoveredDiameterM: Double,
    val recoveredModulusGpa: Double,
    val fallback: Boolean,
    val policyNote: String,
    val completeness: Double,
    val message: String
)

/** 六种案例码加正常码：dispatch 按固定优先级分流，码值与案例一一对应。 */
object FerruleBlankCodes {
    const val CASE_OK = "CASE_OK"
    const val CASE_EMPTY = "CASE_EMPTY"
    const val CASE_ZERO_DIAMETER = "CASE_ZERO_DIAMETER"
    const val CASE_NEGATIVE_LENGTH = "CASE_NEGATIVE_LENGTH"
    const val CASE_ALL_NAN = "CASE_ALL_NAN"
    const val CASE_EXTREME_LARGE = "CASE_EXTREME_LARGE"
    const val CASE_EXTREME_SMALL = "CASE_EXTREME_SMALL"
}

/** 处置口径台账：每种案例一行，写明替换范围；新增案例只在此处补一条。 */
object FerruleBlankPolicies {
    fun policyFor(code: String): String = when (code) {
        FerruleBlankCodes.CASE_EMPTY -> "三项全缺，整体回落默认杖，无原值可保留。"
        FerruleBlankCodes.CASE_ZERO_DIAMETER -> "杖径不存在，杖径回落默认；长度与模量有限值保留。"
        FerruleBlankCodes.CASE_NEGATIVE_LENGTH -> "长度符号不成立，长度回落默认；杖径与模量有限值保留。"
        FerruleBlankCodes.CASE_ALL_NAN -> "三项均未解析成功，整体回落默认杖。"
        FerruleBlankCodes.CASE_EXTREME_LARGE -> "超上限项钳到上限，其余有限值保留；疑似单位填错。"
        FerruleBlankCodes.CASE_EXTREME_SMALL -> "低于下限项钳到下限，其余有限值保留；疑似漏记小数。"
        FerruleBlankCodes.CASE_OK -> "参数在限值内，原样保留，不做替换。"
        else -> "未登记处置口径。"
    }
}
