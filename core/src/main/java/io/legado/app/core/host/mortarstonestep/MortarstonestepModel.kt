package io.legado.app.core.host.mortarstonestep

/**
 * 压榨阶段注记模型（作坊器物口径）。
 * 把一次压榨按压强切为五阶：装料 → 初压 → 紧楔 → 重压 → 滴尽，
 * 本包只做压强落阶判定与阶间推进方向注记，不做真实工序调度。
 */

/** 五阶工序枚举。顺序即压榨推进顺序，统计与界面展示都沿用此序。 */
enum class PressStage {
    /** 装料：尚未起压，料坯入槽。 */
    LOADING,

    /** 初压：轻力贴合料层，开始走油路。 */
    PRELIMINARY,

    /** 紧楔：楔口吃紧，压强抬升。 */
    WEDGING,

    /** 重压：主力施压，出油主体阶段。 */
    HEAVY_PRESS,

    /** 滴尽：高压末尾，余油滴沥。 */
    DRAINING
}

/** 阶间推进方向：用于注记工序是在推进、回退还是原地保持。 */
enum class Transition {
    /** 向更高阶推进（楔吃紧 / 压力上行）。 */
    FORWARD,

    /** 向更低阶回退（泄压 / 松楔）。 */
    BACKWARD,

    /** 停留在同一阶。 */
    HOLD,

    /** 缺少起点阶，无法判定方向。 */
    INVALID
}

/** 某一阶对应的压强区间注记：下界 / 上界与开闭口径一并带出，
 *  便于界面把落阶结果连同区间边界一起展示，不必再反推规则。 */
data class StageRange(
    val stage: PressStage,
    val lowerKpa: Double,
    val upperKpa: Double,
    val lowerClosed: Boolean,
    val upperClosed: Boolean
)

/** 四档压强边界标定（千帕）。
 *  为什么边界做成 Spec 可注入：不同形制榨具的工况区间不同，
 *  测试可替换窄边界验证归属分支；默认值取木榨作坊量级。 */
data class StepSpec(
    val boundaryOne: Double,
    val boundaryTwo: Double,
    val boundaryThree: Double,
    val boundaryFour: Double
) {
    companion object {
        /** 默认四档：30 / 90 / 200 / 380 kPa。
         *  归属口径写死：区间左闭右开，边界值归入高阶。
         *  理由：作坊实操中压力表刚摸到边界，即视为下一阶工序已启动
         *  （楔已吃紧、重压已上闸），工序提醒需提前一拍，故边界归高阶；
         *  顶阶滴尽在 boundaryFour 处闭区间纳入。 */
        val DEFAULT: StepSpec = StepSpec(
            boundaryOne = 30.0,
            boundaryTwo = 90.0,
            boundaryThree = 200.0,
            boundaryFour = 380.0
        )
    }
}

/** 落阶错误码。负压强与 NaN 在物理上不成立，走确定错误状态而不是抛异常。 */
sealed interface StepError {
    /** 压强缺失（NaN / 无穷）或为负，无法落阶。 */
    data object InvalidPressure : StepError
}

/** 一次落阶判定的结果状态。非法时 stage 为 null，压强原样回填便于排查。
 *  transition 为相对上一阶的推进方向；首次判定无上一阶时记 INVALID。 */
data class StepState(
    val stage: PressStage?,
    val pressureKpa: Double,
    val transition: Transition,
    val error: StepError?,
    val snapshotAtMs: Long
) {
    companion object {
        /** 空态：尚未判定时使用，阶段为空、压强为零、方向为 INVALID。 */
        fun empty(nowMs: Long): StepState = StepState(
            stage = null,
            pressureKpa = 0.0,
            transition = Transition.INVALID,
            error = null,
            snapshotAtMs = nowMs
        )
    }
}

/** 宿主接收的事件。判定事件只带原始压强，落阶规则在宿主内固化。 */
sealed interface StepEvent {
    /** 上报一个压强读数（千帕）。 */
    data class Classified(val pressureKpa: Double) : StepEvent

    /** 复位到空态。 */
    data object Reset : StepEvent
}

/** 压强合法性校验：NaN、无穷、负值一律不合法。
 *  适用条件：作坊表压只取非负有限值；任何越界读数先拦截再落阶。 */
internal fun pressureValid(pressureKpa: Double): Boolean {
    if (pressureKpa.isNaN() || pressureKpa.isInfinite()) return false
    return pressureKpa >= 0.0
}

/** 阶序序号：装料为 0，逐阶递增；推进方向比较以此序号为准。 */
internal fun stageOrder(stage: PressStage): Int = stage.ordinal

/** 阶序工序注记：阶名中文与作坊实操要点一并带出，供界面随落阶结果展示。
 *  为什么单独成数据类：区间规则与人文注记分层，规则改动不影响文案字段。 */
data class StageNote(
    val stage: PressStage,
    val label: String,
    val craft: String
)

/** 五阶工序注记表：顺序与枚举一致，文案为作坊器物口径，不作工艺规范承诺。 */
internal fun buildNotes(): List<StageNote> = listOf(
    StageNote(PressStage.LOADING, "装料", "料坯入槽铺平，尚未起压"),
    StageNote(PressStage.PRELIMINARY, "初压", "轻力贴合料层，油路初通"),
    StageNote(PressStage.WEDGING, "紧楔", "楔口吃紧，压强稳步抬升"),
    StageNote(PressStage.HEAVY_PRESS, "重压", "主力施压，出油主体阶段"),
    StageNote(PressStage.DRAINING, "滴尽", "高压末尾，余油滴沥收槽")
)

/** 按标定边界生成五阶区间注记。
 *  口径与落阶规则一致：除顶阶上界开放外，其余均为左闭右开。 */
internal fun buildRanges(spec: StepSpec): List<StageRange> = listOf(
    StageRange(PressStage.LOADING, 0.0, spec.boundaryOne, lowerClosed = true, upperClosed = false),
    StageRange(PressStage.PRELIMINARY, spec.boundaryOne, spec.boundaryTwo, lowerClosed = true, upperClosed = false),
    StageRange(PressStage.WEDGING, spec.boundaryTwo, spec.boundaryThree, lowerClosed = true, upperClosed = false),
    StageRange(PressStage.HEAVY_PRESS, spec.boundaryThree, spec.boundaryFour, lowerClosed = true, upperClosed = false),
    StageRange(PressStage.DRAINING, spec.boundaryFour, Double.POSITIVE_INFINITY, lowerClosed = true, upperClosed = false)
)
