package io.legado.app.core.host.mortarjointstep

/**
 * 凿刻分阶包（mortarjointstep）数据模型。
 *
 * 口径：按凿深（mm）把工序切为五阶——粗凿 / 细凿 / 镂空 / 磨光 / 上色，
 * 给出四档凿深边界与落阶判定。边界归属在枚举区间写死，Host 只做查表。
 */

// 错误码：深度非法同样回错误码对象，不抛异常。
const val MORTARJOINT_STEP_OK = 0
const val MORTARJOINT_STEP_ERR_NAN = 1
const val MORTARJOINT_STEP_ERR_NEGATIVE = 2
const val MORTARJOINT_STEP_ERR_INFINITE = 3

// 四档凿深边界（mm）：相邻两阶的分界值。顺序即工序由浅到深。
// 边界值归高阶，理由见枚举区间注释；本常量表只做展示与校验对照。
const val STEP_BOUNDARY_ONE_MM = 2.0
const val STEP_BOUNDARY_TWO_MM = 4.0
const val STEP_BOUNDARY_THREE_MM = 6.0
const val STEP_BOUNDARY_FOUR_MM = 8.0

/**
 * 五阶枚举。区间约定为左闭右开 [min, max)，恰好在边界值上归高阶：
 * 例如深度恰为 2.0mm 进入细凿而不是粗凿。
 *
 * 归属理由：工匠下刀深度达到上一档下限即视为进入该工序——深度达标才换阶，
 * 浅于阈值留在原阶；这与现场"晋级看是否达标"的口径一致，避免同一深度
 * 在两阶之间反复横跳。最末阶上限取无穷，覆盖最深的上色层。
 */
enum class MortarjointStepStage(
    val label: String,
    val minDepthMm: Double,
    val maxDepthMm: Double
) {
    /** 粗凿：起底开坯，0.0（含）到 2.0（不含）。 */
    ROUGH_CHISEL("粗凿", 0.0, STEP_BOUNDARY_ONE_MM),

    /** 细凿：走形修面，2.0（含）到 4.0（不含）。 */
    FINE_CHISEL("细凿", STEP_BOUNDARY_ONE_MM, STEP_BOUNDARY_TWO_MM),

    /** 镂空：剔地穿空，4.0（含）到 6.0（不含）。 */
    HOLLOW("镂空", STEP_BOUNDARY_TWO_MM, STEP_BOUNDARY_THREE_MM),

    /** 磨光：找平收光，6.0（含）到 8.0（不含）。 */
    POLISH("磨光", STEP_BOUNDARY_THREE_MM, STEP_BOUNDARY_FOUR_MM),

    /** 上色：敷彩罩染，8.0（含）及以上。 */
    COLOR("上色", STEP_BOUNDARY_FOUR_MM, Double.POSITIVE_INFINITY);

    /** 本阶是否为最末阶；最末阶没有下一阶。 */
    fun isLast(): Boolean = this == COLOR

    /** 本阶是否为首阶；首阶没有上一阶。 */
    fun isFirst(): Boolean = this == ROUGH_CHISEL

    /** 本阶进深区间文字：最末阶上限为无穷，单独标注"及以上"。 */
    fun rangeText(): String = if (isLast()) {
        "[$minDepthMm, 及以上)"
    } else {
        "[$minDepthMm, $maxDepthMm)"
    }

    companion object {
        /** 枚举顺序即工序顺序，供取下一阶使用。 */
        val ordered: List<MortarjointStepStage> = values().toList()

        /** 四档边界值，由浅到深，供界面刻度与校验对照。 */
        val boundaries: List<Double> = listOf(
            STEP_BOUNDARY_ONE_MM,
            STEP_BOUNDARY_TWO_MM,
            STEP_BOUNDARY_THREE_MM,
            STEP_BOUNDARY_FOUR_MM
        )
    }
}

/**
 * 工序画像：每阶对应的工具口径、工时系数与预留余量。
 * 工时系数用于同口径比较各阶费力程度；余量为本阶完成后留給下一阶的进深。
 */
data class MortarjointStepProfile(
    val stage: MortarjointStepStage,
    val toolNote: String,
    val effortCoefficient: Double,
    val allowanceMm: Double,
    val depthRangeText: String
)

/**
 * 工序衔接：从当前阶到下一阶，以及晋级所需达到的凿深阈值。
 * 最末阶的 to 为 null，threshold 取无穷表示无后续阈值。
 */
data class MortarjointStepTransition(
    val from: MortarjointStepStage,
    val to: MortarjointStepStage?,
    val thresholdMm: Double
)

/** 落阶结果：命中的工序阶、原始深度、阶序号与下一阶名称。 */
data class MortarjointStepAssignment(
    val stage: MortarjointStepStage,
    val depthMm: Double,
    val stageIndex: Int,
    val nextStageLabel: String?
)

/** 状态密封体：Assigned 落阶成功；Invalid 深度非法。 */
sealed class MortarjointStepState {

    /** 成功落阶态。 */
    data class Assigned(val assignment: MortarjointStepAssignment) : MortarjointStepState()

    /** 非法深度态：错误码 + 中文原因。 */
    data class Invalid(val errorCode: Int, val reason: String) : MortarjointStepState()
}

/** 事件：按深度落阶 / 复位。 */
sealed class MortarjointStepEvent {

    /** 以凿深触发落阶判定。 */
    data class Assign(val depthMm: Double) : MortarjointStepEvent()

    /** 清空最近落阶结果。 */
    data object Reset : MortarjointStepEvent()
}
