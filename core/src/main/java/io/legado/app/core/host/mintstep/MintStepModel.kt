package io.legado.app.core.host.mintstep

/**
 * 成色阶包：把金属成色切为纯/九/八/七/杂五阶，给阶边界与落阶判定。
 * 成色口径：0.0–1.0 之间的纯比值（如 0.90 即足九成），不接百分比数值。
 * 等值归属写死：各阶下界含入本阶，上界不含；边界值永不悬空。
 */

/** 五阶枚举：label 为馆藏惯用阶名；lowerBound 为本阶下界（含）。 */
enum class MintStepGrade(
    val label: String,
    val lowerBound: Double,
) {
    PURE("纯", 0.990),
    NINE("九", 0.900),
    EIGHT("八", 0.800),
    SEVEN("七", 0.700),
    MIXED("杂", 0.0);

    /** 本阶上界：纯阶封顶 1.0，其余取上一阶下界；杂阶下界为 0。 */
    fun upperBound(): Double = when (this) {
        PURE -> 1.0
        NINE -> PURE.lowerBound
        EIGHT -> NINE.lowerBound
        SEVEN -> EIGHT.lowerBound
        MIXED -> SEVEN.lowerBound
    }
}

/** 阶边界规格：默认按传世铜钱常用口径，可注入自定义阈值做专藏对照。 */
data class MintStepSpec(
    val pureAt: Double = 0.990,
    val nineAt: Double = 0.900,
    val eightAt: Double = 0.800,
    val sevenAt: Double = 0.700,
)

/** 判定错误码：非有限、越界、负值分别成码，Host 不抛异常。 */
enum class MintStepError(val code: String, val reason: String) {
    OK("S00", "落阶成立"),
    E_NON_FINITE("S01", "成色含 NaN 或无穷大"),
    E_NEGATIVE("S02", "成色不得为负"),
    E_OVER_ONE("S03", "成色不得大于 1.0"),
}

/** 落阶结果：带阶位、带宽、距上下界余量、相邻阶名与贴界标记；失败时阶位兜底杂阶。 */
data class MintStepResult(
    val fineness: Double,
    val grade: MintStepGrade,
    val bandLabel: String,
    val lowerBound: Double,
    val upperBound: Double,
    val marginToUpper: Double,
    val marginToLower: Double,
    val ordinal: Int,
    val isAtBoundary: Boolean,
    val nextUpLabel: String,
    val nextDownLabel: String,
    val error: MintStepError,
)

/** 批次汇总：五阶分项加主导阶与合法占比，供馆藏成色结构对照。 */
data class MintStepSummary(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val pureCount: Int,
    val nineCount: Int,
    val eightCount: Int,
    val sevenCount: Int,
    val mixedCount: Int,
    val dominant: MintStepGrade,
    val validRatio: Double,
)

/** 宿主状态机：Idle 待判；Ready 持最近落阶结果；Failed 持错误码与原始成色。 */
sealed class MintStepState {
    data object Idle : MintStepState()
    data class Ready(val result: MintStepResult) : MintStepState()
    data class Failed(val error: MintStepError, val fineness: Double) : MintStepState()
}

/** 宿主动作：Classify 判一次成色；Reset 清空状态回到 Idle。 */
sealed class MintStepAction {
    data class Classify(val fineness: Double) : MintStepAction()
    data object Reset : MintStepAction()
}

/** 判定常量：成色合法区间固定 [0,1]，集中在此便于口径复核。 */
object MintStepRules {
    const val MIN_FINENESS: Double = 0.0
    const val MAX_FINENESS: Double = 1.0
}
