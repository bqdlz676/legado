package io.legado.app.core.host.silkreelform

/**
 * 丝车形制推算结果。
 *
 * 约定：errorCode 非零时，所有数值字段返回兜底定值（0 或 0.0），调用方据此
 * 判定是否采用；本类不持有可空字段，禁止 null 出现在结果链路里。
 *
 * @param usableLength 可缫丝长，单位米；等于茧数乘单茧丝长。
 * @param cocoonsNeeded 达成 targetLength 所需茧数，单位枚；无法反推时记 0。
 * @param reelTurns 丝框圈数；等于可缫丝长除以丝车周长。
 * @param rawWeightGrams 估算生丝净重，单位克；按纤度由丝长折算。
 * @param lengthZhang 丝长折市丈。
 * @param lengthChi 丝长折市尺。
 * @param fullFrames 绕满的整框数。
 * @param remainderTurns 不满一框的余圈数。
 * @param cocoonInputWeightGrams 投茧总重估算，单位克。
 * @param estimatedYieldRate 估算出丝率，可用丝长占理论满产的比例。
 * @param lengthPerFrame 每框满卷丝长，单位米。
 * @param frameUtilization 丝框利用率：可绕丝长占满框容量的比例。
 * @param wasteGrams 估算缫折损耗，单位克；按投茧重乘损耗基准。
 * @param targetFrames 达成目标长所需的框数估算，不足一框按一框记。
 * @param errorCode 错误码：0 正常；1 茧数为负；2 茧层率越界；3 周长非法；
 * 4 目标长非法；5 输入含 NaN 或无穷；6 输入超上限。
 * @param warnings 工艺提示条目，正常结果也可携带提示，不阻断采用。
 * @param note 人话说明，便于日志与界面直接展示。
 */
data class SilkReelStats(
    val usableLength: Double,
    val cocoonsNeeded: Int,
    val reelTurns: Double,
    val rawWeightGrams: Double,
    val lengthZhang: Double,
    val lengthChi: Double,
    val fullFrames: Int,
    val remainderTurns: Double,
    val cocoonInputWeightGrams: Double,
    val estimatedYieldRate: Double,
    val lengthPerFrame: Double,
    val frameUtilization: Double,
    val wasteGrams: Double,
    val targetFrames: Int,
    val errorCode: Int,
    val warnings: List<String>,
    val note: String
) {

    companion object {
        /** 正常结果码，唯一允许下游采用数值字段的状态。 */
        const val OK = 0

        /** 茧数为负：枚数不能小于零。 */
        const val ERR_COUNT_NEGATIVE = 1

        /** 茧层率不在 [0.0, 1.0] 区间。 */
        const val ERR_RATE_OUT_OF_RANGE = 2

        /** 周长非正、低于下界或高于上界；零值在此被拦截以杜绝除零。 */
        const val ERR_CIRCUMFERENCE = 3

        /** 目标长为负或超过上限。 */
        const val ERR_TARGET = 4

        /** 输入含 NaN 或无穷值。 */
        const val ERR_NON_FINITE = 5

        /** 茧数超上限，按极巨异常处理。 */
        const val ERR_COUNT_OVERSIZED = 6

        /** 空结果工厂：所有数值归零，只带错误码与说明。 */
        fun empty(code: Int, note: String): SilkReelStats =
            SilkReelStats(
                usableLength = 0.0,
                cocoonsNeeded = 0,
                reelTurns = 0.0,
                rawWeightGrams = 0.0,
                lengthZhang = 0.0,
                lengthChi = 0.0,
                fullFrames = 0,
                remainderTurns = 0.0,
                cocoonInputWeightGrams = 0.0,
                estimatedYieldRate = 0.0,
                lengthPerFrame = 0.0,
                frameUtilization = 0.0,
                wasteGrams = 0.0,
                targetFrames = 0,
                errorCode = code,
                warnings = emptyList(),
                note = note
            )
    }

    /** 是否可被下游采用：只有错误码为 0 时数值才可信。 */
    val isValid: Boolean
        get() = errorCode == OK

    /** 是否带有工艺提示。 */
    val hasWarning: Boolean
        get() = warnings.isNotEmpty()

    /** 错误码中文释义；正常结果返回空串。 */
    fun errorText(): String = when (errorCode) {
        OK -> ""
        ERR_COUNT_NEGATIVE -> "茧数为负"
        ERR_RATE_OUT_OF_RANGE -> "茧层率越界"
        ERR_CIRCUMFERENCE -> "周长非法"
        ERR_TARGET -> "目标长非法"
        ERR_NON_FINITE -> "输入含非数值"
        ERR_COUNT_OVERSIZED -> "茧数超上限"
        else -> "未知错误"
    }
}
