package io.legado.app.core.host.castmoldstep

/**
 * 范铸分阶注记模型：把一件釜坯的壁厚归入五道范铸工序之一。
 *
 * 为什么落档为只读对象：分阶结果要回写到料单与工序牌上，
 * 中途改写会造成同一坯件在两阶重复排产；故判定一次定档。
 * 适用条件：壁厚以毫米计；非法入参时 stepId 落 0，由 errorCode 说明。
 */
data class CastMoldStepModel(
    val wallThickness: Double,  // 被测壁厚（毫米）
    val stepId: Int,            // 阶次 1–5；0 表示入参非法，未入阶
    val stepName: String,       // 制范 / 熔铁 / 浇铸 / 清砂 / 开刃磨口
    val lowerBound: Double,     // 本阶壁厚下限（含）
    val upperBound: Double,     // 本阶壁厚上限（不含）；末阶用上限语义记无穷大
    val workload: Double,       // 本阶工艺负荷系数：排产工时折算口径
    val errorCode: Int,         // 0 已入阶；其余为错误码，见 Host 常量
    val message: String         // 人读注记：落阶依据或越界原因
) {
    /** 是否已成功归入某一道工序。 */
    val isClassified: Boolean
        get() = errorCode == 0 && stepId in 1..5

    /** 是否为末道工序：磨口之后不再回流上一阶。 */
    val isFinalStage: Boolean
        get() = stepId == CastMoldStepHost.STEP_GRINDING

    /** 壁厚距本阶中点的偏差：正值偏厚、负值偏薄；非法入参返回 0。 */
    fun deviationFromMidpoint(): Double {
        if (!isClassified) return 0.0
        val midpoint = (lowerBound + upperBound) / 2.0
        return wallThickness - midpoint
    }

    /** 本阶壁厚区间文本：半开区间写法，与归属口径一致。 */
    fun rangeText(): String =
        if (isClassified) "[$lowerBound, $upperBound)" else "未入阶"

    /** 是否处于后段工序（清砂及磨口）：收尾排产对照口径。 */
    val isLateStage: Boolean
        get() = stepId == CastMoldStepHost.STEP_CLEANING ||
            stepId == CastMoldStepHost.STEP_GRINDING
}
