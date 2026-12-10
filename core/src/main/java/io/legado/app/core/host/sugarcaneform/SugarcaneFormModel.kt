package io.legado.app.core.host.sugarcaneform

/**
 * 蔗料形制模型：记录一捆蔗料入磨前的称量与推算结果。
 *
 * 为什么用不可变 data class：古法制糖注记只做一次性核算，结果随原料称量而定，
 * 后续环节不改写本次推算；不可变可避免批次之间互相污染。
 * 适用条件：本类只承载数据与错误码，不含任何计算动作，推算统一在 Host 内完成。
 */
data class SugarcaneFormModel(
    val stalkWeight: Double,
    val sugarRatio: Double,
    val fiberRatio: Double,
    val juiceAvailable: Double,
    val sugarYield: Double,
    val bagasse: Double,
    val errorCode: Int,
    val errorMsg: String
) {

    /**
     * 是否为合格形制。
     * 判定理由：除错误码为 0 外，三项推算结果必须有限且非负；
     * 出现 NaN、Inf 或负值都说明中途口径崩坏，不能进入下一道工序。
     */
    val isValid: Boolean
        get() = errorCode == CODE_OK &&
            juiceAvailable.isFinite() && sugarYield.isFinite() && bagasse.isFinite() &&
            juiceAvailable >= 0.0 && sugarYield >= 0.0 && bagasse >= 0.0

    companion object {
        /** 合格：称量与比率均在古法可接受范围内。 */
        const val CODE_OK = 0

        /** 重量非法：重量为零、为负或无法称量。 */
        const val CODE_WEIGHT_INVALID = 101

        /** 含糖率越界：不在 0–1 闭区间内。 */
        const val CODE_SUGAR_OUT_OF_RANGE = 102

        /** 纤维率越界：不在 0–1 闭区间内。 */
        const val CODE_FIBER_OUT_OF_RANGE = 103

        /** 物料矛盾：含糖率与纤维率之和超过 1，蔗料其余成分已不足，配方不成立。 */
        const val CODE_MATERIAL_CONFLICT = 104

        /** 非有限入参：NaN 或正负无穷，无法参与四则运算。 */
        const val CODE_NON_FINITE = 105

        /** 成糖估算浮动：点估计上下浮动一成；单捆区间与批次汇总共用同一口径。 */
        const val SUGAR_MARGIN = 0.10

        /**
         * 入参全废时的兜底模型。
         * 为什么推算字段一律归零：越界料本就不该出汁出糖，归零后下游聚合只计合格料，
         * 不会把错误数值混入批次总量；返回对象本身永不 null。
         */
        fun invalid(errorCode: Int, errorMsg: String): SugarcaneFormModel =
            SugarcaneFormModel(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, errorCode, errorMsg)
    }
}
