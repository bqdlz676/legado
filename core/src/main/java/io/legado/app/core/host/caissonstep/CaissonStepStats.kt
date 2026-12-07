package io.legado.app.core.host.caissonstep

/**
 * 藻井落阶结果。
 *
 * 结果对象携带阶号、阶名、阶区间与形制提示；非法入参回确定对象，
 * 阶号落 0、区间落零值，绝不返回 null。
 */
data class CaissonStepStats(
    /** 原始录入层数，回查用；非法时原样保留。 */
    val layers: Int,
    /** 阶号 1..5；非法落 0。 */
    val stepIndex: Int,
    /** 阶名回显，恒非空。 */
    val stepName: String,
    /** 本阶下界（含）。 */
    val lowerBound: Int,
    /** 本阶上界（含）。 */
    val upperBound: Int,
    /** 形制提示：奇数层为空文本，偶数层给并入相邻阶的说明。 */
    val parityNote: String,
    /** 阶序权重：阶号越大等级越高，供排序对照。 */
    val rankWeight: Int,
    /** 本阶代表奇数层数；非法落 0。 */
    val representative: Int,
    /** 等级名分回显，恒非空。 */
    val grade: String,
    /** 区间标签回显，如 “1–2 层”；非法落空文本。 */
    val bandLabel: String,
    /** 与本阶代表层数的差值（绝对值）；非法落 0。 */
    val distanceToRepresentative: Int,
    /** 是否恰好落在阶边界上。 */
    val onBoundary: Boolean,
    /** 边界位置：下界 / 上界 / 阶内；非法回“未定”。 */
    val boundaryKind: String,
    /** 是否标准奇数层。 */
    val standard: Boolean,
    /** 错误码：0 合法；1 低于下限；2 高于上限；3 非数值；4 空输入。 */
    val errorCode: Int
) {

    // 合法判定只看错误码；形制提示不阻断使用。
    val valid: Boolean
        get() = errorCode == ERR_OK

    // 是否偶数层并入：仅回显用，不影响错误码。
    val evenAdjusted: Boolean
        get() = parityNote.isNotEmpty()

    companion object {
        const val ERR_OK = 0
        const val ERR_TOO_LOW = 1
        const val ERR_TOO_HIGH = 2
        const val ERR_NAN = 3
        const val ERR_EMPTY = 4

        // 非法回退对象：阶号、区间、权重落零，阶名回“未定阶”。
        fun invalid(layers: Int, code: Int, note: String): CaissonStepStats =
            CaissonStepStats(
                layers = layers,
                stepIndex = 0,
                stepName = CaissonStepModel.stepNameOf(0),
                lowerBound = 0,
                upperBound = 0,
                parityNote = note,
                rankWeight = 0,
                representative = 0,
                grade = CaissonStepModel.stepGradeOf(0),
                bandLabel = "",
                distanceToRepresentative = 0,
                onBoundary = false,
                boundaryKind = "未定",
                standard = false,
                errorCode = code
            )

        // 合法结果统一装配口：宿主只填阶号与层数，区间与名分查表得出。
        fun ok(
            layers: Int,
            stepIndex: Int,
            note: String
        ): CaissonStepStats {
            val lower = CaissonStepModel.STEP_LOWER[stepIndex - 1]
            val upper = CaissonStepModel.STEP_UPPER[stepIndex - 1]
            val representative = CaissonStepModel.STEP_REPRESENTATIVES[stepIndex - 1]
            val distance = kotlin.math.abs(layers - representative)
            val boundary = layers == lower || layers == upper
            val kind = when {
                layers == lower -> "下界"
                layers == upper -> "上界"
                else -> "阶内"
            }
            return CaissonStepStats(
                layers = layers,
                stepIndex = stepIndex,
                stepName = CaissonStepModel.stepNameOf(stepIndex),
                lowerBound = lower,
                upperBound = upper,
                parityNote = note,
                rankWeight = stepIndex,
                representative = representative,
                grade = CaissonStepModel.stepGradeOf(stepIndex),
                bandLabel = "${lower}–${upper} 层",
                distanceToRepresentative = distance,
                onBoundary = boundary,
                boundaryKind = kind,
                standard = CaissonStepModel.isStandardLayer(layers),
                errorCode = ERR_OK
            )
        }
    }
}
