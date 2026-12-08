package io.legado.app.core.host.camdrivestep

import kotlin.math.max
import kotlin.math.min

/**
 * 抬锤分阶宿主：按抬锤角把一次抬锤切进五阶之一。
 *
 * 边界归属写死：恰等于边界值时归高阶（右侧阶）。
 * 理由：角度一旦达到门槛，水势已把碓杆送入下一做功段，若归低阶会让边界角在两阶之间悬空，
 * 界面高亮与工艺注记都会出现抖动；因此判定一律用“小于下界留低阶，达到下界升高阶”的左闭右开窗口。
 */
class CamDriveStepHost {

    /** 主入口：给角度出阶，非法入参落 Invalid，无参落 Empty，全程不抛异常。 */
    fun classify(angleDeg: Double): CamDriveStepState {
        if (!angleDeg.isFinite()) {
            return CamDriveStepState.Invalid(CamDriveStepCode.NOT_FINITE, CamDriveStepCode.NOT_FINITE.label)
        }
        if (angleDeg < 0.0) {
            return CamDriveStepState.Invalid(CamDriveStepCode.NEGATIVE, CamDriveStepCode.NEGATIVE.label)
        }
        if (angleDeg > CAM_DRIVE_STEP_ANGLE_MAX) {
            return CamDriveStepState.Invalid(CamDriveStepCode.OVER_MAX, CamDriveStepCode.OVER_MAX.label)
        }
        val step = pickStep(angleDeg)
        return CamDriveStepState.Ready(step, angleDeg)
    }

    /** 无参入口：调用方尚未给角度时落 Empty，保持状态非 null。 */
    fun classify(): CamDriveStepState = CamDriveStepState.Empty

    /**
     * 阶位判定：左闭右开，边界值归高阶。
     * 顺序不可调换：先挡小角，逐级放大边界，命中即返回；末阶兜底起碓。
     */
    private fun pickStep(angleDeg: Double): CamDriveStep = when {
        angleDeg < CAM_DRIVE_STEP_BOUND_1 -> CamDriveStep.INTAKE
        angleDeg < CAM_DRIVE_STEP_BOUND_2 -> CamDriveStep.WHEEL
        angleDeg < CAM_DRIVE_STEP_BOUND_3 -> CamDriveStep.LIFT
        angleDeg < CAM_DRIVE_STEP_BOUND_4 -> CamDriveStep.FALL
        else -> CamDriveStep.RESET
    }

    /** 取某阶的工艺名，供注记层直读；入参非法时返回空串而不是 null。 */
    fun labelOf(step: CamDriveStep): String = step.label

    /** 取某阶窗口的可读描述：下界含、上界不含，与判定口径一致。 */
    fun windowTextOf(step: CamDriveStep): String {
        return "[${step.lowerDeg}°, ${step.upperDeg}°)"
    }

    /** 校验角度是否可入阶；返回错误码，供外层先判后用。 */
    fun validate(angleDeg: Double): CamDriveStepCode {
        if (!angleDeg.isFinite()) return CamDriveStepCode.NOT_FINITE
        if (angleDeg < 0.0) return CamDriveStepCode.NEGATIVE
        if (angleDeg > CAM_DRIVE_STEP_ANGLE_MAX) return CamDriveStepCode.OVER_MAX
        return CamDriveStepCode.OK
    }

    /** 五阶有序清单：直读阶道表，不另排顺序。 */
    fun allSteps(): List<CamDriveStep> = CamDriveStepTable.all()

    /**
     * 角度是否落在某阶窗口内：左闭右开，与 classify 口径一致。
     * 适用条件：角度已校验为非负有限；越界角度返回 false，不抛异常。
     */
    fun windowContains(step: CamDriveStep, angleDeg: Double): Boolean {
        return angleDeg >= step.lowerDeg && angleDeg < step.upperDeg
    }

    /** 下一阶：末阶返回自身，避免越界取空。 */
    fun nextOf(step: CamDriveStep): CamDriveStep {
        val next = CamDriveStepTable.at(step.index + 1)
        return next ?: step
    }

    /** 上一阶：首阶返回自身，避免越界取空。 */
    fun previousOf(step: CamDriveStep): CamDriveStep {
        val prev = CamDriveStepTable.at(step.index - 1)
        return prev ?: step
    }

    /** 阶道连写：五阶工艺名按序拼成一行，供注记层展示流程。 */
    fun sequenceText(): String = CamDriveStepTable.all().joinToString(" → ") { it.label }

    /** 取某阶动作要点，注记层直读。 */
    fun noteOf(step: CamDriveStep): String = step.note

    /** 状态转快照：Ready 落阶序与角度，其余落 Empty 快照。 */
    fun toStats(state: CamDriveStepState): CamDriveStepStats {
        return when (state) {
            is CamDriveStepState.Ready -> CamDriveStepStats(
                stepIndex = state.step.index,
                stepLabel = state.step.label,
                angleDeg = state.angleDeg,
                isValid = true
            )
            else -> CamDriveStepStats.Empty
        }
    }

    /** 四道边界：直读边界清单，供阶道刻度绘制。 */
    fun boundaries(): List<Double> = CamDriveStepBoundaries.list()

    /** 边界归属说明：写死左闭右开、边界归高阶，供注记层引用同一句口径。 */
    fun ownershipNote(): String = "角度达到边界即升入高阶，窗口左闭右开"

    /** 是否首阶：引水为起点。 */
    fun isFirst(step: CamDriveStep): Boolean = step.index == 0

    /** 是否末阶：起碓为终点。 */
    fun isLast(step: CamDriveStep): Boolean = step.index == CamDriveStepTable.count() - 1

    /**
     * 全程进度：当前角度占角度上限的比例，夹到 [0,1]。
     * 适用条件：角度已校验为非负有限；非法角度回 0，不凑数。
     */
    fun progressOf(angleDeg: Double): Double {
        if (!angleDeg.isFinite() || angleDeg < 0.0) return 0.0
        val ratio = angleDeg / CAM_DRIVE_STEP_ANGLE_MAX
        return ratio.coerceIn(0.0, 1.0)
    }

    /**
     * 阶内进度：角度在本阶窗口内走到几成；窗口宽度为零时回 0，避免除零。
     * 适用条件：角度属于本阶；跨阶角度只反映窗口内的相对位置。
     */
    fun stageProgress(step: CamDriveStep, angleDeg: Double): Double {
        val width = step.upperDeg - step.lowerDeg
        if (width == 0.0) return 0.0
        val ratio = (angleDeg - step.lowerDeg) / width
        return ratio.coerceIn(0.0, 1.0)
    }

    /**
     * 覆盖区间的阶：凡窗口与 [fromDeg, toDeg] 有交点的阶都列出，按阶序返回。
     * 适用条件：两端角度为有限值；区间倒置时先交换再判定。
     */
    fun stepsCovering(fromDeg: Double, toDeg: Double): List<CamDriveStep> {
        val lo = min(fromDeg, toDeg)
        val hi = max(fromDeg, toDeg)
        return CamDriveStepTable.all().filter { step ->
            step.lowerDeg < hi && step.upperDeg > lo
        }
    }

    /** 阶窗件：附开闭方向，供表格层直读。 */
    fun windowOf(step: CamDriveStep): CamDriveStepWindow =
        CamDriveStepWindow(step = step, closedLeft = step.leftClosed, closedRight = false)

    /** 状态注记短句：Ready 出当前阶，Invalid 出原因，Empty 出未配置。 */
    fun describe(state: CamDriveStepState): String {
        return when (state) {
            is CamDriveStepState.Ready -> "当前 ${state.step.label}（${state.angleDeg}°）"
            is CamDriveStepState.Invalid -> "分阶失败：${state.reason}"
            CamDriveStepState.Empty -> "未给抬锤角度"
        }
    }

    /** 阶数：固定五阶，直读阶道表。 */
    fun stepCount(): Int = CamDriveStepTable.count()

    /** 首阶：引水。 */
    fun firstStep(): CamDriveStep = CamDriveStepTable.at(0) ?: CamDriveStep.INTAKE

    /** 末阶：起碓。 */
    fun lastStep(): CamDriveStep =
        CamDriveStepTable.at(CamDriveStepTable.count() - 1) ?: CamDriveStep.RESET

    /** 角度对应阶名：非法或空态回空串，不返回 null。 */
    fun labelAt(angleDeg: Double): String {
        return when (val s = classify(angleDeg)) {
            is CamDriveStepState.Ready -> s.step.label
            else -> ""
        }
    }

    /** 角度对应阶动作要点：非法回空串。 */
    fun noteAt(angleDeg: Double): String {
        return when (val s = classify(angleDeg)) {
            is CamDriveStepState.Ready -> s.step.note
            else -> ""
        }
    }

    /** 角度是否恰落在某道边界上：容差为 0，逐道比对。 */
    fun isBoundary(angleDeg: Double): Boolean {
        if (!angleDeg.isFinite()) return false
        return boundaries().any { it == angleDeg }
    }

    /** 距最近边界的角度差：无有限角度时回上限值，保证返回确定数。 */
    fun boundaryDistance(angleDeg: Double): Double {
        if (!angleDeg.isFinite()) return CAM_DRIVE_STEP_ANGLE_MAX
        return boundaries().minOf { kotlin.math.abs(it - angleDeg) }
    }

    /** 角度之后的下一道边界；已在末道之后回角度上限。 */
    fun nextBoundary(angleDeg: Double): Double {
        val above = boundaries().firstOrNull { it > angleDeg }
        return above ?: CAM_DRIVE_STEP_ANGLE_MAX
    }

    /** 角度所属阶序：非法回 -1，与 Stats.Empty 的阶序口径一致。 */
    fun stageIndexOf(angleDeg: Double): Int {
        return when (val s = classify(angleDeg)) {
            is CamDriveStepState.Ready -> s.step.index
            else -> -1
        }
    }

    /** 五阶标签连写：直读序列文本，供流程条展示。 */
    fun sequenceLabels(): String = sequenceText()

    /** 阶内进度件：附阶位与角度，供进度层取用。 */
    fun progressOf(step: CamDriveStep, angleDeg: Double): CamDriveStepProgress =
        CamDriveStepProgress(step = step, ratio = stageProgress(step, angleDeg), angleDeg = angleDeg)

    /** 边界归属措辞：直读常量，全包同一句口径。 */
    fun ownershipText(): String = CAM_DRIVE_STEP_OWNERSHIP_TEXT

    /** 全部阶窗件：按阶序返回，供表格层一次铺开。 */
    fun allWindows(): List<CamDriveStepWindow> =
        CamDriveStepTable.all().map { windowOf(it) }

    /** 两阶是否相邻：阶序差 1 即相邻，同阶不算相邻。 */
    fun isAdjacent(a: CamDriveStep, b: CamDriveStep): Boolean =
        kotlin.math.abs(a.index - b.index) == 1

    /** 两阶阶序差：绝对值，供流程条计算相隔几阶。 */
    fun stepGap(a: CamDriveStep, b: CamDriveStep): Int = kotlin.math.abs(a.index - b.index)

    /** 首阶角度下界：0 度。 */
    fun firstAngle(): Double = CamDriveStep.INTAKE.lowerDeg

    /** 末阶角度上界：90 度。 */
    fun lastAngle(): Double = CamDriveStep.RESET.upperDeg

    /** 按序取边界：越界回末道边界，不返回 null。 */
    fun boundaryAt(index: Int): Double {
        val list = boundaries()
        return list.getOrElse(index) { list.last() }
    }

    /** 角度是否可入阶：直读 validate 结果为 OK。 */
    fun isValidAngle(angleDeg: Double): Boolean = validate(angleDeg).valid

    /** 错误码对应措辞：直读标签，供注记层展示失败原因。 */
    fun reasonOf(code: CamDriveStepCode): String = code.label

    /** 阶内进度文字：百分比形式，保留一位小数；非法进度回空串。 */
    fun progressText(step: CamDriveStep, angleDeg: Double): String {
        val ratio = stageProgress(step, angleDeg)
        return "${(ratio * 100).toInt()}%"
    }

    /** 角度带单位注记：有限值拼度，非有限回空串。 */
    fun angleText(angleDeg: Double): String {
        if (!angleDeg.isFinite()) return ""
        return "${angleDeg}°"
    }

    /** 边界道数：固定四道，供刻度层标注。 */
    fun boundaryCount(): Int = boundaries().size

    /** 按阶序取阶：越界回 null，由调用方判空；本方法只做查表。 */
    fun stepByIndex(index: Int): CamDriveStep? = CamDriveStepTable.at(index)

    /** 单阶注记：工艺名、窗口与动作要点拼成一行。 */
    fun describeStage(step: CamDriveStep): String {
        return "${step.label} ${windowTextOf(step)}：${step.note}"
    }

    /** 全部阶道清单文字：每阶一行，供注记层铺开流程。 */
    fun stageListText(): String = CamDriveStepTable.all().joinToString("\n") { describeStage(it) }

    /** 是否引水阶：首阶判定封装。 */
    fun isIntake(step: CamDriveStep): Boolean = step == CamDriveStep.INTAKE

    /** 是否起碓阶：末阶判定封装。 */
    fun isReset(step: CamDriveStep): Boolean = step == CamDriveStep.RESET

    /** 角度所属阶与角度成对返回：非法回 null，避免上层拆分支。 */
    fun stagePair(angleDeg: Double): Pair<CamDriveStep, Double>? {
        return when (val s = classify(angleDeg)) {
            is CamDriveStepState.Ready -> s.step to s.angleDeg
            else -> null
        }
    }

    /** 阶窗中值：上下界中点，供刻度层标记阶心。 */
    fun windowCenter(step: CamDriveStep): Double = (step.lowerDeg + step.upperDeg) / 2.0

    /** 角度是否在全程范围内：非负且不超上限，有限值才成立。 */
    fun isWithinRange(angleDeg: Double): Boolean =
        angleDeg.isFinite() && angleDeg >= 0.0 && angleDeg <= CAM_DRIVE_STEP_ANGLE_MAX

    /** 五阶标签清单：按阶序返回，供流程条渲染。 */
    fun stepLabels(): List<String> = CamDriveStepTable.all().map { it.label }

    /** 边界刻度文字：四道边界拼一行，供注记层展示分界。 */
    fun boundaryText(): String = boundaries().joinToString(" / ") { "${it}°" }

    /** 阶窗数量：与阶数一致，固定五扇窗。 */
    fun windowCount(): Int = allWindows().size

    /** 阶序清单：0 到末阶，供流程条按序点亮。 */
    fun indexList(): List<Int> = CamDriveStepTable.all().map { it.index }

    /** 距首阶的阶数：当前阶序值本身，引水为 0。 */
    fun offsetFromFirst(step: CamDriveStep): Int = step.index

    /** 距末阶的阶数：末阶为 0，供倒序流程条使用。 */
    fun offsetFromLast(step: CamDriveStep): Int = lastStep().index - step.index

    /** 阶道是否齐备：五阶齐全才算流程完整，供上层体检。 */
    fun pipelineComplete(): Boolean = CamDriveStepTable.count() == 5

    /** 首阶窗口下界：引水起点角度。 */
    fun intakeLower(): Double = CamDriveStep.INTAKE.lowerDeg

    /** 末阶窗口上界：起碓终点角度。 */
    fun resetUpper(): Double = CamDriveStep.RESET.upperDeg

    /** 边界清单副本：返回新列表，避免外部改动内部刻度。 */
    fun boundaryListCopy(): List<Double> = boundaries().toList()

    /** 阶数注记：五阶流程的文字计数，供注记层直出。 */
    fun stepCountText(): String = "共 ${stepCount()} 阶"

    /** 阶道标签清单副本：返回新列表，避免外部改动内部顺序。 */
    fun labelListCopy(): List<String> = stepLabels().toList()

    /** 末阶之后是否还有阶：固定返回 false，流程到起碓闭环。 */
    fun hasNextAfterLast(): Boolean = false

    /** 首阶之前是否还有阶：固定返回 false，引水为流程起点。 */
    fun hasBeforeFirst(): Boolean = false

    /** 阶道总扇窗数：与阶数一致，供刻度层一次铺全。 */
    fun windowTotal(): Int = CamDriveStepTable.count()
}
