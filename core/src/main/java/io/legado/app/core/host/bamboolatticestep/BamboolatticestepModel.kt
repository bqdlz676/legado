package io.legado.app.core.host.bamboolatticestep

// 分阶包口径：按笼径把编圈工序切五阶（劈篾/编底/围圈/装屉/上盖），
// 四档边界写死，边界值归属在宿主件判定处注明理由；越界返回错误码对象。

/** 分阶校验与边界常量；边界值只在此处维护，便于按匠作实测回改。 */
object StepBounds {
    // 笼径下限：低于该值不构成可用笼屉，按非法入参处理。
    const val MIN_DIAMETER_CM: Double = 0.1
    // 笼径上限：超过该值超出作坊常用尺度，判极巨非法。
    const val MAX_DIAMETER_CM: Double = 120.0
    // 第一档边界 6 cm：小于该径只到劈篾工序。
    const val BOUNDARY_1: Double = 6.0
    // 第二档边界 12 cm：达到该径进入围圈工序。
    const val BOUNDARY_2: Double = 12.0
    // 第三档边界 20 cm：达到该径进入装屉工序。
    const val BOUNDARY_3: Double = 20.0
    // 第四档边界 32 cm：达到该径进入上盖工序。
    const val BOUNDARY_4: Double = 32.0
}

/** 五道工序枚举：order 为工序先后序号，label 为匠作口语阶名。 */
enum class LatticeStage(val order: Int, val label: String) {
    STRIP(1, "劈篾"),
    BOTTOM(2, "编底"),
    RING(3, "围圈"),
    TRAY(4, "装屉"),
    LID(5, "上盖"),
    ;

    /** 阶名回显：供统计与结果展示逐字使用。 */
    fun display(): String = label
}

/** 分阶入参：只取笼径一项，阶位由宿主件按边界判定。 */
data class LatticeInput(val diameterCm: Double)

/** 分阶错误码：区分非数值、负径与越界三类，便于上层分流兜底。 */
enum class LatticeErrorCode(val code: String, val label: String) {
    DIAMETER_NOT_A_NUMBER("S-D-NAN", "笼径非数值"),
    DIAMETER_NEGATIVE("S-D-NEG", "笼径为负"),
    DIAMETER_OUT_OF_RANGE("S-D-RANGE", "笼径越界"),
    ;
}

/** 分阶结果密封类：Assigned 装落阶工序，Invalid 装错误码与原始入参回显。 */
sealed class LatticeResult {
    /** 已落阶：工序、序号、判定依据边界一并记录，便于复核归属。 */
    data class Assigned(
        val diameterCm: Double,
        val stage: LatticeStage,
        val stageIndex: Int,
        val boundaryNote: String,
    ) : LatticeResult()

    /** 非法分阶：错误码 + 原因 + 原始入参回显。 */
    data class Invalid(
        val errorCode: LatticeErrorCode,
        val reason: String,
        val raw: LatticeInput,
    ) : LatticeResult()
}

/** 边界描述：一档边界连接左右两阶，数值与归属规则一并留档，便于复核。 */
data class StageBoundary(
    val value: Double,
    val lowStage: LatticeStage,
    val highStage: LatticeStage,
    val note: String,
)

/** 边界目录：四档边界集中陈列，左阶为开区间末端，右阶为闭下界首阶。 */
object StageCatalog {
    // 清单顺序与边界数值从小到大一致；新增工序档位时只在此追加。
    val boundaries: List<StageBoundary> = listOf(
        StageBoundary(StepBounds.BOUNDARY_1, LatticeStage.STRIP, LatticeStage.BOTTOM, "6 cm 归编底"),
        StageBoundary(StepBounds.BOUNDARY_2, LatticeStage.BOTTOM, LatticeStage.RING, "12 cm 归围圈"),
        StageBoundary(StepBounds.BOUNDARY_3, LatticeStage.RING, LatticeStage.TRAY, "20 cm 归装屉"),
        StageBoundary(StepBounds.BOUNDARY_4, LatticeStage.TRAY, LatticeStage.LID, "32 cm 归上盖"),
    )

    /** 按数值查边界；未命中返回 null，供上层判断是否落在档位上。 */
    fun boundaryAt(value: Double): StageBoundary? =
        boundaries.firstOrNull { it.value == value }
}

/** 批次阶位计数：五阶各一件计数，另加非法件数，供统计件直接落位。 */
data class StepStageCount(
    val strip: Int,
    val bottom: Int,
    val ring: Int,
    val tray: Int,
    val lid: Int,
    val invalid: Int,
) {
    /** 空批次：全零起点。 */
    companion object {
        val Empty: StepStageCount = StepStageCount(0, 0, 0, 0, 0, 0)
    }

    /** 已落阶总数：五阶相加，不含非法件。 */
    fun assignedTotal(): Int = strip + bottom + ring + tray + lid
}

/** 宿主状态密封类：Idle 初始，Assigned 承载最近落阶，Failed 仅记错误码。 */
sealed class LatticeState {
    /** 初始空态：尚未收到分阶请求。 */
    data object Idle : LatticeState()

    /** 已落阶：保存最近一次分阶结果。 */
    data class Assigned(val result: LatticeResult.Assigned) : LatticeState()

    /** 失败态：入参非法被拦截，只保留错误码与原因。 */
    data class Failed(val errorCode: LatticeErrorCode, val reason: String) : LatticeState()
}

/** 宿主事件密封类：分阶请求带原始入参；Reset 回到 Idle。 */
sealed class LatticeHostEvent {
    /** 请求落阶；nowMs 由调用方注入，宿主件不自取系统钟。 */
    data class AssignRequested(val input: LatticeInput, val nowMs: Long) : LatticeHostEvent()

    /** 复位事件：清空最近结果，回到 Idle。 */
    data object Reset : LatticeHostEvent()
}
