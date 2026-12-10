package io.legado.app.core.host.molasscaskblank

/**
 * 六种兜底模型：空料、零糖、负秤、全 NaN、极巨、极微各归一类确定对象。
 *
 * 为什么把兜底单独建模：工序链路任何一环拿到坏输入都不能崩、不能出 null，
 * 每类坏料都有明确处置注记与是否救回标记，台账可追溯是哪一种兜底接住的。
 * 适用条件：只承载归一后的数值与处置结论，分类与钳位在 Host 内完成。
 */
data class MolasscaskBlankModel(
    val caseCode: Int,
    val caseName: String,
    val weight: Double,
    val sugarRatio: Double,
    val status: String,
    val recovered: Boolean,
    val errorCode: Int
) {

    /** 是否为可继续工序的合法料：兜底类一律不算合格。 */
    val isUsable: Boolean
        get() = caseCode == CASE_NORMAL && errorCode == CODE_OK

    companion object {
        /** 合法料：不在六类兜底之内。 */
        const val CASE_NORMAL = 0

        /** 兜底一·空蔗料：重量为零，无料可磨。 */
        const val CASE_EMPTY = 1

        /** 兜底二·零含糖率：有料但榨不出糖。 */
        const val CASE_ZERO_SUGAR = 2

        /** 兜底三·负重量：称量笔误，负值钳零救回。 */
        const val CASE_NEGATIVE = 3

        /** 兜底四·参数全 NaN：数值崩坏，取中性默认值。 */
        const val CASE_ALL_NAN = 4

        /** 兜底五·极巨：超单捆上限，钳到上限救回。 */
        const val CASE_OVERSIZE = 5

        /** 兜底六·极微：低于称量下限，钳到下限救回。 */
        const val CASE_TINY = 6

        /** 合法：归一后数值可用。 */
        const val CODE_OK = 0

        /** 兜底接住：数值经钳位或默认值处置。 */
        const val CODE_SAFEGUARDED = 401

        /** 参数崩坏：NaN 无法钳位，只能取中性默认。 */
        const val CODE_BROKEN = 402

        /** 单捆重量上限（斤）：超过视为记秤串档，迂回钳位。 */
        const val UPPER_WEIGHT = 100000.0

        /** 单捆重量下限（斤）：低于此视为样品料或漏记，迂回钳位。 */
        const val LOWER_WEIGHT = 0.001

        /** 中性默认重量：NaN 兜底时取用，保证下游不为空。 */
        const val DEFAULT_WEIGHT = 0.0

        /** 中性默认含糖率：NaN 兜底时取用。 */
        const val DEFAULT_SUGAR = 0.0
    }
}
