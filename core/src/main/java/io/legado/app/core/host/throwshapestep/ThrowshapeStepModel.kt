package io.legado.app.core.host.throwshapestep

/**
 * 成形分阶模型（throwshapestep）。
 * 盆作工艺把坯体壁厚随工序推进逐段减薄，本模型用壁厚落阶反推当前所处工序段。
 */

/** 五道成形工序：揉泥 → 拉坯 → 修足 → 开孔 → 素烧。 */
enum class StepStage(val label: String) {
    KNEAD("揉泥"),
    THROW("拉坯"),
    TRIM("修足"),
    PIERCE("开孔"),
    BISCUIT("素烧")
}

/**
 * 分阶错误码。
 * 壁厚本身不合法时不强行落阶，用错误码固定原因，避免把废坯误判成某道工序。
 */
enum class StepErr {
    OK,            // 落阶有效
    INFINITE,      // 壁厚非有限（NaN 或无穷）
    NEGATIVE,      // 壁厚为负，厚度不可为负
    OVER_MAX,      // 壁厚超工艺上限
    UNDER_MIN      // 壁厚低于工艺下限（正但过薄，记为废薄样）
}

/** 档位信息：工序段、厚度区间下界与上界、一句话工艺说明。 */
data class StepBandInfo(
    val stage: StepStage,
    val low: Double,
    val high: Double,
    val description: String
)

/** 厚薄走向：相邻两批壁厚比较后的工艺进度方向。 */
enum class StepTrend {
    PROGRESSED,  // 变薄，工序向前
    REGRESSED,   // 变厚，工序回退
    STEADY       // 相等，停留本阶
}

/**
 * 分阶出参。
 * 有效时 stage 落定、bandIndex 为档位列（0 起）；非法时 stage 为 null、bandIndex 为 -1。
 */
data class ThrowshapeStepOutcome(
    val err: StepErr,
    val stage: StepStage?,
    val bandIndex: Int,
    val thickness: Double
) {
    /** 仅错误码 OK 时落阶有效。 */
    val isValid: Boolean get() = err == StepErr.OK

    companion object {
        /** 非法兜底：stage 置 null，档位 -1，厚度原样带回便于追溯。 */
        fun fail(err: StepErr, thickness: Double): ThrowshapeStepOutcome =
            ThrowshapeStepOutcome(err, null, -1, thickness)

        /** 有效出参：落定工序与档位。 */
        fun ok(stage: StepStage, bandIndex: Int, thickness: Double): ThrowshapeStepOutcome =
            ThrowshapeStepOutcome(StepErr.OK, stage, bandIndex, thickness)
    }
}
