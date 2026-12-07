package io.legado.app.core.host.coilbindstep

/**
 * 盘绳分阶输入：草绳直径，单位厘米。
 * 为什么只传单一绳径：五阶归属完全由绳径档位决定，蒲团尺寸等参数不参与本层判定。
 */
data class CoilBindStepInput(
    val ropeDiameterCm: Double
)

/**
 * 分阶结果：[stepIndex] 1~5 对应五道工序，[boundaryHit] 标识是否恰落在分界值上。
 * 非法入参时 [valid] 为 false，stepIndex 取 0，由 errorCode 分支处理，不抛异常。
 */
data class CoilBindStepResult(
    val valid: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val stepIndex: Int,
    val stepKey: String,
    val stepName: String,
    val ropeDiameterCm: Double,
    val boundaryHit: Boolean
) {
    companion object {
        const val CODE_OK = 0
        const val CODE_NON_FINITE = 1
        const val CODE_NEGATIVE = 2

        // 四道分界值（厘米），把绳径切成五阶。归属口径写死：分界值归入高阶（含边界）。
        // 理由：恰在分界的绳径偏粗，按后道工序处置更稳妥；若归低阶，粗绳会被误送回前道返工。
        const val BOUNDARY_1 = 0.30
        const val BOUNDARY_2 = 0.60
        const val BOUNDARY_3 = 1.00
        const val BOUNDARY_4 = 1.50

        // 浮点比较容差：直径判定按工艺档位，1e-9 以内视为恰在边界，避免二进制尾数抖动。
        const val EPS = 1e-9

        const val STEP_SELECTION = "SELECTION" // 选草：最细草料，尚不能成绳
        const val STEP_TWISTING = "TWISTING"     // 搓绳：细股拧成绳坯
        const val STEP_BASE = "BASE"            // 盘底：中等绳径铺底圈
        const val STEP_EDGE = "EDGE"            // 缠边：偏粗绳径包外圈
        const val STEP_CAPPING = "CAPPING"      // 封顶：最粗绳径收口压顶
    }
}
