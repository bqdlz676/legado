package io.legado.app.core.host.mortarjointstep

/**
 * 凿刻分阶宿主：按凿深查表落阶，深度非法回 Invalid，不抛异常。
 *
 * 边界归属由枚举区间写死（左闭右开、边界归高阶）；
 * Host 不另造比较口径，只做区间命中、画像查表与下一阶衔接。
 */
class MortarjointStepHost {

    private var lastState: MortarjointStepState = MortarjointStepState.Invalid(
        MORTARJOINT_STEP_ERR_NAN, "尚未输入凿深"
    )

    private var assignCalls: Int = 0
    private var invalidCalls: Int = 0
    private var effortSum: Double = 0.0

    // 各阶命中次数：键为阶名称，供统计快照分阶汇总。
    private val stageHits = mutableMapOf<String, Int>()

    /** 工序画像表：阶 → 工具口径、工时系数、预留余量。 */
    private val profiles: Map<MortarjointStepStage, MortarjointStepProfile> = mapOf(
        MortarjointStepStage.ROUGH_CHISEL to MortarjointStepProfile(
            stage = MortarjointStepStage.ROUGH_CHISEL,
            toolNote = "宽刃扁凿开坯",
            effortCoefficient = 1.0,
            allowanceMm = 2.0,
            depthRangeText = "[0.0, 2.0)"
        ),
        MortarjointStepStage.FINE_CHISEL to MortarjointStepProfile(
            stage = MortarjointStepStage.FINE_CHISEL,
            toolNote = "窄刃修凿走形",
            effortCoefficient = 1.2,
            allowanceMm = 1.5,
            depthRangeText = "[2.0, 4.0)"
        ),
        MortarjointStepStage.HOLLOW to MortarjointStepProfile(
            stage = MortarjointStepStage.HOLLOW,
            toolNote = "镂空凿与钢丝锯剔地",
            effortCoefficient = 1.6,
            allowanceMm = 1.0,
            depthRangeText = "[4.0, 6.0)"
        ),
        MortarjointStepStage.POLISH to MortarjointStepProfile(
            stage = MortarjointStepStage.POLISH,
            toolNote = "砂石磨块找平收光",
            effortCoefficient = 0.8,
            allowanceMm = 0.5,
            depthRangeText = "[6.0, 8.0)"
        ),
        MortarjointStepStage.COLOR to MortarjointStepProfile(
            stage = MortarjointStepStage.COLOR,
            toolNote = "排笔分层罩染",
            effortCoefficient = 0.6,
            allowanceMm = 0.0,
            depthRangeText = "[8.0, 及以上)"
        )
    )

    /** 最近一次落阶状态。 */
    fun state(): MortarjointStepState = lastState

    /**
     * 主入口：先排除 NaN / 负 / 无穷，再按区间落阶。
     * 负深度无工艺意义，直接判非法；NaN 必须先于大小比较排除。
     */
    fun assign(depthMm: Double): MortarjointStepState {
        if (depthMm.isNaN()) {
            return adoptInvalid(MORTARJOINT_STEP_ERR_NAN)
        }
        if (depthMm.isInfinite()) {
            return adoptInvalid(MORTARJOINT_STEP_ERR_INFINITE)
        }
        if (depthMm < 0.0) {
            return adoptInvalid(MORTARJOINT_STEP_ERR_NEGATIVE)
        }
        val stage = stageFor(depthMm)
        val index = MortarjointStepStage.ordered.indexOf(stage)
        val nextLabel = nextStageLabel(stage)
        val profile = profiles.getValue(stage)
        assignCalls += 1
        effortSum += profile.effortCoefficient
        stageHits[stage.label] = (stageHits[stage.label] ?: 0) + 1
        lastState = MortarjointStepState.Assigned(
            MortarjointStepAssignment(
                stage = stage,
                depthMm = depthMm,
                stageIndex = index,
                nextStageLabel = nextLabel
            )
        )
        return lastState
    }

    /**
     * 区间命中：遍历有序阶，深度落在 [min, max) 即命中。
     * 最末阶 max 为无穷，天然兜住上限以上的深度。
     */
    private fun stageFor(depthMm: Double): MortarjointStepStage {
        for (stage in MortarjointStepStage.ordered) {
            if (depthMm >= stage.minDepthMm && depthMm < stage.maxDepthMm) {
                return stage
            }
        }
        // 理论上不可达：最末阶上限为无穷；兜底返回最末阶，避免落空。
        return MortarjointStepStage.COLOR
    }

    /** 取下一阶名称；最末阶返回 null，表示工序到头。 */
    private fun nextStageLabel(stage: MortarjointStepStage): String? {
        if (stage.isLast()) {
            return null
        }
        val index = MortarjointStepStage.ordered.indexOf(stage)
        return MortarjointStepStage.ordered[index + 1].label
    }

    /** 取上一阶；首阶返回 null，表示工序已到起点。 */
    fun previousStage(stage: MortarjointStepStage): MortarjointStepStage? {
        if (stage.isFirst()) {
            return null
        }
        val index = MortarjointStepStage.ordered.indexOf(stage)
        return MortarjointStepStage.ordered[index - 1]
    }

    /** 工序画像查表；表内覆盖全部枚举，取不到时回退首阶画像。 */
    fun profile(stage: MortarjointStepStage): MortarjointStepProfile =
        profiles[stage] ?: profiles.getValue(MortarjointStepStage.ROUGH_CHISEL)

    /** 最近一次成功落阶画像；非法态返回 null。 */
    fun currentProfile(): MortarjointStepProfile? = when (lastState) {
        is MortarjointStepState.Assigned ->
            profile((lastState as MortarjointStepState.Assigned).assignment.stage)
        is MortarjointStepState.Invalid -> null
    }

    /**
     * 衔接关系：当前阶到下一阶，阈值为下一阶下限。
     * 最末阶 to 为 null，阈值取无穷，表示无后续晋级线。
     */
    fun transition(stage: MortarjointStepStage): MortarjointStepTransition {
        if (stage.isLast()) {
            return MortarjointStepTransition(stage, null, Double.POSITIVE_INFINITY)
        }
        val index = MortarjointStepStage.ordered.indexOf(stage)
        val next = MortarjointStepStage.ordered[index + 1]
        return MortarjointStepTransition(stage, next, next.minDepthMm)
    }

    /** 四档边界值只读列表，供界面刻度绘制。 */
    fun boundaries(): List<Double> = MortarjointStepStage.boundaries

    /** 工序阶总数，供进度环分段。 */
    fun stageCount(): Int = MortarjointStepStage.ordered.size

    /** 按序号取阶名；越界返回 null，不抛异常。 */
    fun labelAt(index: Int): String? =
        MortarjointStepStage.ordered.getOrNull(index)?.label

    /** 阶工时系数直读，供费力程度排序。 */
    fun effortOf(stage: MortarjointStepStage): Double =
        profile(stage).effortCoefficient

    /** 阶预留余量直读，供下一阶下料参考。 */
    fun allowanceOf(stage: MortarjointStepStage): Double =
        profile(stage).allowanceMm

    /** 阶进深区间文字直读，供图例展示。 */
    fun rangeOf(stage: MortarjointStepStage): String = profile(stage).depthRangeText

    /** 阶进深下限直读。 */
    fun minDepthOf(stage: MortarjointStepStage): Double = stage.minDepthMm

    /** 阶进深上限直读；最末阶为无穷。 */
    fun maxDepthOf(stage: MortarjointStepStage): Double = stage.maxDepthMm

    /** 深度是否可落阶：有限且非负；不修改状态。 */
    fun isValidDepth(depthMm: Double): Boolean =
        !depthMm.isNaN() && !depthMm.isInfinite() && depthMm >= 0.0

    /** 全部阶名按工序顺序排列，供图例与对照展示。 */
    fun orderedLabels(): List<String> =
        MortarjointStepStage.ordered.map { it.label }

    /** 安全查表：深度非法时返回 null，合法时返回命中阶。 */
    fun stageAt(depthMm: Double): MortarjointStepStage? =
        if (isValidDepth(depthMm)) stageFor(depthMm) else null

    /** 记录非法态并累计计数。 */
    private fun adoptInvalid(code: Int): MortarjointStepState {
        invalidCalls += 1
        lastState = MortarjointStepState.Invalid(code, reasonOf(code))
        return lastState
    }

    /** 错误码到中文原因映射。 */
    private fun reasonOf(code: Int): String = when (code) {
        MORTARJOINT_STEP_OK -> "深度合法"
        MORTARJOINT_STEP_ERR_NAN -> "凿深为非数值（NaN）"
        MORTARJOINT_STEP_ERR_NEGATIVE -> "凿深不能为负"
        MORTARJOINT_STEP_ERR_INFINITE -> "凿深不能为无穷大"
        else -> "未知非法凿深"
    }

    /** 复位：清空状态、计数、工时累计与分阶命中表。 */
    fun reset() {
        assignCalls = 0
        invalidCalls = 0
        effortSum = 0.0
        stageHits.clear()
        lastState = MortarjointStepState.Invalid(
            MORTARJOINT_STEP_ERR_NAN, "尚未输入凿深"
        )
    }

    /** 成功落阶次数。 */
    fun assignCallCount(): Int = assignCalls

    /** 非法深度次数。 */
    fun invalidCallCount(): Int = invalidCalls

    /** 累计工时系数和，供统计件比较费力程度。 */
    fun effortTotal(): Double = effortSum

    /** 成功态当前阶序号；非法态返回 -1，供统计件区分。 */
    fun currentStageIndex(): Int = when (lastState) {
        is MortarjointStepState.Assigned ->
            (lastState as MortarjointStepState.Assigned).assignment.stageIndex
        is MortarjointStepState.Invalid -> -1
    }

    /** 分阶命中表只读快照，供统计件读取。 */
    fun stageHitMap(): Map<String, Int> = stageHits.toMap()

    /** 当前阶中文简述：阶名加工具口径；非法态给出原因。 */
    fun describe(): String = when (lastState) {
        is MortarjointStepState.Assigned -> {
            val a = (lastState as MortarjointStepState.Assigned).assignment
            val p = profile(a.stage)
            "${a.stage.label}｜${p.toolNote}｜余量 ${p.allowanceMm} mm"
        }
        is MortarjointStepState.Invalid ->
            (lastState as MortarjointStepState.Invalid).reason
    }
}
