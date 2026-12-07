package io.legado.app.core.host.cocoonboilstep

/**
 * 单个工序阶的命中计数与占比。
 *
 * @param stageIndex 阶下标，0 选茧、1 煮茧、2 索绪、3 缫丝、4 络丝。
 * @param stageName 阶名，与 [CocoonBoilModel.STAGE_NAMES] 对齐。
 * @param count 本阶命中的采样点数。
 * @param fraction 本阶占有效样本的比例，0.0–1.0；无有效样本时记 0。
 * @param advice 本阶工艺提示。
 */
data class CocoonBoilStageCount(
    val stageIndex: Int,
    val stageName: String,
    val count: Int,
    val fraction: Double,
    val advice: String
)

/**
 * 批次落阶汇总结果。
 *
 * @param stages 五阶计数，顺序固定，缺阶也补 0，便于界面固定列位渲染。
 * @param total 参与落阶的有效样本数。
 * @param invalidCount 无效样本数（NaN、无穷）；无效样本不计入任何一阶。
 * @param invalidRatio 无效样本占比，0.0–1.0。
 * @param warmest 有效样本最高温；无有效样本记 NaN 由上层识别。
 * @param coldest 有效样本最低温；无有效样本记 NaN 由上层识别。
 * @param dominantStageIndex 命中最多的阶下标；并列取靠前阶，无有效样本记 -1。
 * @param isStable 是否全部有效样本落在同一阶。
 * @param drift 冷暖极差：最高温减最低温；无有效样本记 NaN。
 * @param boundaryCount 恰好落在四档边界上的样本数。
 * @param errorCode 0 正常；5 整批含非数值且无有效样本；6 批次空。
 * @param note 人话说明。
 */
data class CocoonBoilStats(
    val stages: List<CocoonBoilStageCount>,
    val total: Int,
    val invalidCount: Int,
    val invalidRatio: Double,
    val warmest: Double,
    val coldest: Double,
    val dominantStageIndex: Int,
    val isStable: Boolean,
    val drift: Double,
    val boundaryCount: Int,
    val errorCode: Int,
    val note: String
) {

    companion object {
        const val OK = 0
        const val ERR_NON_FINITE = 5
        const val ERR_EMPTY = 6

        /** 空结果工厂：五阶计数全 0，只带错误码。 */
        fun empty(code: Int, note: String, invalid: Int, total: Int): CocoonBoilStats =
            CocoonBoilStats(
                stages = CocoonBoilModel.STAGE_NAMES.mapIndexed { i, name ->
                    CocoonBoilStageCount(i, name, 0, 0.0, CocoonBoilModel.STAGE_ADVICE[i])
                },
                total = 0,
                invalidCount = invalid,
                invalidRatio = if (total + invalid == 0) 0.0 else invalid.toDouble() / (total + invalid),
                warmest = Double.NaN,
                coldest = Double.NaN,
                dominantStageIndex = -1,
                isStable = false,
                drift = Double.NaN,
                boundaryCount = 0,
                errorCode = code,
                note = note
            )
    }

    /** 是否存在可采用的有效样本。 */
    val hasValidSample: Boolean
        get() = total > 0

    /** 样本总数（有效加无效）。 */
    val sampleTotal: Int
        get() = total + invalidCount
}
