package io.legado.app.core.host.flyerframestep

/**
 * 牵伸分阶注记模型（flyerframestep）。
 *
 * 口径：把一道牵伸倍数归入梳棉 / 制条 / 粗纱 / 细纱 / 络筒五个工艺阶段。
 * 本包只做阶段判定与边界归属，不计算产量；越界输入以错误码返回，不抛异常。
 */

/** 五个牵伸阶段，rank 自低阶到高阶递增，便于排序与边界比较。 */
enum class DraftStage(val label: String, val rank: Int) {
    WINDING("络筒", 1),
    CARDING("梳棉", 2),
    DRAWING("制条", 3),
    ROVING("粗纱", 4),
    SPINNING("细纱", 5)
}

/**
 * 牵伸分阶结果。
 *
 * @param draftRatio 录入牵伸倍数，原样回传便于溯源。
 * @param stage 落定阶段；非法入参为 null。
 * @param onBoundary 是否恰好落在四条边界值之一上。
 * @param errorCode 状态码，OK 表示阶段判定有效。
 */
data class DraftStepModel(
    val draftRatio: Double,
    val stage: DraftStage?,
    val onBoundary: Boolean,
    val errorCode: String
) {

    val isValid: Boolean
        get() = errorCode == CODE_OK

    companion object {

        /** 阶段判定有效。 */
        const val CODE_OK = "OK"

        /** 牵伸倍数为 NaN 或无穷大，无法参与比较。 */
        const val CODE_NAN = "E_NAN"

        /** 牵伸倍数小于等于 0：牵伸为负或零在纺纱口径下不成立。 */
        const val CODE_RANGE = "E_RANGE"

        /** 牵伸倍数高于细纱阶段上限：超出本注记覆盖的工艺范围。 */
        const val CODE_OVER = "E_OVER"

        /** 构造非法兜底结果：stage 置 null，保证调用方不拿到歧义阶段。 */
        fun fallback(draftRatio: Double, code: String): DraftStepModel =
            DraftStepModel(
                draftRatio = draftRatio,
                stage = null,
                onBoundary = false,
                errorCode = code
            )
    }
}

/** 阶段边界常量。四条边界把五阶切开，归属规则在 Host 内写死。 */
object DraftStepConst {

    /** 络筒与梳棉边界：1.2。 */
    const val BOUND_LOW = 1.2

    /** 梳棉与制条边界：3.0。 */
    const val BOUND_MID1 = 3.0

    /** 制条与粗纱边界：6.0。 */
    const val BOUND_MID2 = 6.0

    /** 粗纱与细纱边界：12.0。 */
    const val BOUND_MID3 = 12.0

    /** 细纱阶段上限：60.0，超过即越界。 */
    const val RATIO_MAX = 60.0

    /** 全部边界值集合，用于判定一条记录是否恰好踩在分界线上。 */
    val BOUNDARIES: List<Double> = listOf(BOUND_LOW, BOUND_MID1, BOUND_MID2, BOUND_MID3)

    /**
     * 五阶段自低到高的有序清单。
     * 统计层按此顺序排版，避免每次重新枚举排序，也保证阶段名次稳定。
     */
    val STAGE_ORDER: List<DraftStage> = listOf(
        DraftStage.WINDING,
        DraftStage.CARDING,
        DraftStage.DRAWING,
        DraftStage.ROVING,
        DraftStage.SPINNING
    )
}
