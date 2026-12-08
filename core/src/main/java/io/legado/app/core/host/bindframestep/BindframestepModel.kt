package io.legado.app.core.host.bindframestep

// 五阶工序常量：选叶 → 晒压 → 剪形 → 包边 → 装柄。
// 为什么分这五阶：蒲扇从原料到成扇的工序先后固定，分阶便于按扇面径派工与领料到对应工序。
const val STAGE_UNKNOWN = 0
const val STAGE_PICK = 1
const val STAGE_PRESS = 2
const val STAGE_CUT = 3
const val STAGE_EDGE = 4
const val STAGE_HANDLE = 5

// 四档扇面径边界（cm）：8 / 16 / 24 / 32，把量程切成五段。
// 适用条件：扇面径在 [0, 60] 内参与落阶；越界或脏值归 STAGE_UNKNOWN。
const val BOUND_1 = 8.0
const val BOUND_2 = 16.0
const val BOUND_3 = 24.0
const val BOUND_4 = 32.0
const val STEP_DIAMETER_MIN = 0.0
const val STEP_DIAMETER_MAX = 60.0

// 状态码：0 落阶成功；1 数值脏；2 径越界。
const val STEP_OK = 0
const val STEP_ERR_NUMERIC = 1
const val STEP_ERR_RANGE = 2

// 四档边界有序表：落阶与统计共用同一份边界，避免两处口径漂移。
val BOUNDARIES: List<Double> = listOf(BOUND_1, BOUND_2, BOUND_3, BOUND_4)

// 各阶中文工序名，下标与工序号对齐，0 号兜底为未定阶。
val STAGE_NAMES: Map<Int, String> = mapOf(
    STAGE_UNKNOWN to "未定阶",
    STAGE_PICK to "选叶",
    STAGE_PRESS to "晒压",
    STAGE_CUT to "剪形",
    STAGE_EDGE to "包边",
    STAGE_HANDLE to "装柄"
)

// 数值可用性：非 NaN 非无穷；脏值不允许进入边界比较。
fun usableStepNumber(v: Double): Boolean {
    return !v.isNaN() && !v.isInfinite()
}

// 状态码转中文判读；未知码兜底。
fun stepMessageOf(code: Int): String {
    return when (code) {
        STEP_OK -> "落阶成功"
        STEP_ERR_NUMERIC -> "入参含 NaN 或无穷"
        STEP_ERR_RANGE -> "扇面径越界"
        else -> "未判读"
    }
}

/**
 * 包边分阶注记模型：记录落阶结果、所属边界段与判读说明。
 * 边界段用 lower/upper 双值回写，便于台账复核阶段归属。
 */
data class BindframestepModel(
    val diameter: Double,
    val stage: Int,
    val stageName: String,
    val lower: Double,
    val upper: Double,
    val code: Int,
    val message: String
) {

    /** 是否已落到有效工序阶；未定阶不参与工序统计。 */
    fun isSettled(): Boolean {
        return stage != STAGE_UNKNOWN
    }

    /** 阶段文字描述：左闭右开，末阶上界开口；越界条目回落未定段。 */
    fun segmentLabel(): String {
        return when (stage) {
            STAGE_PICK -> "[0, $BOUND_1)"
            STAGE_PRESS -> "[$BOUND_1, $BOUND_2)"
            STAGE_CUT -> "[$BOUND_2, $BOUND_3)"
            STAGE_EDGE -> "[$BOUND_3, $BOUND_4)"
            STAGE_HANDLE -> "[$BOUND_4, +∞)"
            else -> "未定段"
        }
    }

    /** 是否末阶装柄：末阶之后无后续工序，排产时据此收口。 */
    fun isLastStage(): Boolean {
        return stage == STAGE_HANDLE
    }

    /** 段宽：上界减下界；末阶按量程上限收口，未定条目回落零。 */
    fun segmentWidth(): Double {
        if (!isSettled()) return 0.0
        return upper - lower
    }
}
