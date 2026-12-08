package io.legado.app.core.host.joinerystep

/**
 * 榫接阶—分阶判定 Host。
 * 职责：把榫肩余量映射到五阶工序之一；四档边界值归属写死，非法余量返回错误码对象，不抛异常。
 *
 * 边界归属规则（写死，不改）：恰在边界值上的余量归入前一阶（余量更大、阶序更小的一侧）。
 * 理由：余量等于阈值时，木料尚未磨去该阈值量，榫肩仍偏厚；若归入后一阶等于提前放行到精加工，
 * 一旦测量有误差就会出现榫肩不足。保守归前一阶，留给后续工序再修，损失可控。
 */
object JoineryStepHost {

    /** 边界一：3.5 工分，开料与刨光分界。 */
    const val BOUND_RAW_PLANE = 3.5
    /** 边界二：2.0 工分，刨光与开榫分界。 */
    const val BOUND_PLANE_TENON = 2.0
    /** 边界三：1.0 工分，开榫与拼装分界。 */
    const val BOUND_TENON_ASSEMBLE = 1.0
    /** 边界四：0.3 工分，拼装与上漆分界。 */
    const val BOUND_ASSEMBLE_LACQUER = 0.3
    /** 余量上限：超过视为未开料毛料，退回越界。 */
    const val MAX_MARGIN = 20.0

    /** 边界归属说明：对外固定文案，测试与报表都引用这一条。 */
    const val ATTRIBUTION = "边界值归前一阶（余量更大侧）"

    /** 五阶规格表：区间与完工要求一一对应，落阶与报表都从这张表取口径。 */
    private val SPECS: List<JoineryStageSpec> = listOf(
        JoineryStageSpec(
            JoineryStepCatalog.STAGE_RAW, "开料", BOUND_RAW_PLANE, Double.POSITIVE_INFINITY,
            "按毛料下锯，留足刨削余量"
        ),
        JoineryStageSpec(
            JoineryStepCatalog.STAGE_PLANE, "刨光", BOUND_PLANE_TENON, BOUND_RAW_PLANE,
            "四面刨平，修正弯曲与锯痕"
        ),
        JoineryStageSpec(
            JoineryStepCatalog.STAGE_TENON, "开榫", BOUND_TENON_ASSEMBLE, BOUND_PLANE_TENON,
            "凿出榫头榫眼，肩线留修量"
        ),
        JoineryStageSpec(
            JoineryStepCatalog.STAGE_ASSEMBLE, "拼装", BOUND_ASSEMBLE_LACQUER, BOUND_TENON_ASSEMBLE,
            "试装合缝，校准方正"
        ),
        JoineryStageSpec(
            JoineryStepCatalog.STAGE_LACQUER, "上漆", 0.0, BOUND_ASSEMBLE_LACQUER,
            "表面净光，准备髹漆"
        )
    )

    /**
     * 主入口：先有限性、再非正、再超上限，最后落阶；任何分支不抛异常。
     * 为什么校验与落阶收口在本方法：余量归属只在此处按固定顺位判定，外部不就地改阶序与区间，
     * 保证同一余量重复落阶结论一致，越界余量带回确定错误码而不留半成品阶位。
     */
    fun classify(input: JoineryStepInput): JoineryStepResult {
        if (!input.isFinite()) {
            return JoineryStepResult.invalid(
                JoineryStepResult.ERR_NON_FINITE,
                "余量为 NaN 或无穷大，无法落阶",
                input.margin
            )
        }
        if (input.margin <= 0.0) {
            return JoineryStepResult.invalid(
                JoineryStepResult.ERR_NON_POSITIVE,
                "余量 ${input.margin} 非正，榫肩已无加工余地",
                input.margin
            )
        }
        if (input.margin > MAX_MARGIN) {
            return JoineryStepResult.invalid(
                JoineryStepResult.ERR_OVER_LIMIT,
                "余量 ${input.margin} 超上限 $MAX_MARGIN，属未开料毛料",
                input.margin
            )
        }
        return placeOnStage(input.margin)
    }

    /** 落阶核心：按区间由粗到细判断；区间下闭上开，即边界值归余量更大的前一阶。 */
    private fun placeOnStage(margin: Double): JoineryStepResult = when {
        margin >= BOUND_RAW_PLANE -> buildStage(JoineryStepCatalog.STAGE_RAW, margin)
        margin >= BOUND_PLANE_TENON -> buildStage(JoineryStepCatalog.STAGE_PLANE, margin)
        margin >= BOUND_TENON_ASSEMBLE -> buildStage(JoineryStepCatalog.STAGE_TENON, margin)
        margin >= BOUND_ASSEMBLE_LACQUER -> buildStage(JoineryStepCatalog.STAGE_ASSEMBLE, margin)
        else -> buildStage(JoineryStepCatalog.STAGE_LACQUER, margin)
    }

    /** 组装合法结果：规格从表中取，区间与工序名保持同一口径。 */
    private fun buildStage(stageIndex: Int, margin: Double): JoineryStepResult {
        val spec = specOf(stageIndex)
        return JoineryStepResult(
            ok = true,
            errorCode = JoineryStepResult.OK,
            message = "余量落阶：${JoineryStepCatalog.nameOf(stageIndex)}",
            stageIndex = stageIndex,
            stageName = JoineryStepCatalog.nameOf(stageIndex),
            tierLabel = spec?.requirement ?: "未知档",
            margin = margin,
            lowerBound = spec?.lowerBound ?: 0.0,
            upperBound = spec?.upperBound ?: 0.0,
            boundaryAttribution = ATTRIBUTION
        )
    }

    /** 按阶序取工序规格；越序返回 null，由调用方走兜底文案。 */
    fun specOf(stageIndex: Int): JoineryStageSpec? =
        SPECS.firstOrNull { it.index == stageIndex }

    /** 四档边界值清单：按从粗到细排列，供文档与测试对账。 */
    fun boundaryList(): List<Double> =
        listOf(BOUND_RAW_PLANE, BOUND_PLANE_TENON, BOUND_TENON_ASSEMBLE, BOUND_ASSEMBLE_LACQUER)

    /** 边界值自检：给定阈值，返回它按规则应归入的阶序，供测试与文档对账。 */
    fun stageOfBoundary(boundary: Double): Int = when (boundary) {
        BOUND_RAW_PLANE -> JoineryStepCatalog.STAGE_RAW
        BOUND_PLANE_TENON -> JoineryStepCatalog.STAGE_PLANE
        BOUND_TENON_ASSEMBLE -> JoineryStepCatalog.STAGE_TENON
        BOUND_ASSEMBLE_LACQUER -> JoineryStepCatalog.STAGE_ASSEMBLE
        else -> -1
    }

    /** 下一阶提示：已在最后一阶返回自身；非法结果返回 -1。 */
    fun nextStage(result: JoineryStepResult): Int {
        if (!result.ok) return -1
        return if (result.stageIndex >= JoineryStepCatalog.names.lastIndex) {
            result.stageIndex
        } else {
            result.stageIndex + 1
        }
    }

    /** 是否最后一阶：上漆之后不再有工序；非法结果视为否。 */
    fun isLastStage(result: JoineryStepResult): Boolean =
        result.ok && result.stageIndex == JoineryStepCatalog.STAGE_LACQUER

    /** 余量距下一阶阈值还差多少：正值表示还要修掉该余量；最后一阶返回 0.0。 */
    fun marginToNextBound(result: JoineryStepResult): Double {
        if (!result.ok) return 0.0
        return when (result.stageIndex) {
            JoineryStepCatalog.STAGE_RAW -> result.margin - BOUND_RAW_PLANE
            JoineryStepCatalog.STAGE_PLANE -> result.margin - BOUND_PLANE_TENON
            JoineryStepCatalog.STAGE_TENON -> result.margin - BOUND_TENON_ASSEMBLE
            JoineryStepCatalog.STAGE_ASSEMBLE -> result.margin - BOUND_ASSEMBLE_LACQUER
            else -> 0.0
        }
    }

    /** 结果描述：一句话带阶序、工序名与余量，供日志与清单直出。 */
    fun describe(result: JoineryStepResult): String = when {
        !result.ok -> "越界：${result.message}"
        else -> "${result.stageName}（余量 ${result.margin}）：${result.tierLabel}"
    }

    /** 工序顺序名表：从粗到细，供进度条与清单逐阶展示。 */
    fun stageOrder(): List<String> = JoineryStepCatalog.names

    /** 余量是否在可加工区间内：合法落阶即视为可继续加工；非法结果为否。 */
    fun isWorkable(result: JoineryStepResult): Boolean = result.ok

    /** 余量档位文案：直接取结果里的档级标签，非法结果由调用方走越界文案。 */
    fun marginBand(result: JoineryStepResult): String = result.tierLabel

    /** 规格表条数：固定五阶，供自检与文档对账。 */
    fun specCount(): Int = SPECS.size

    /** 边界档位数：四档阈值，与 boundaryList 长度一致。 */
    fun boundaryCount(): Int = boundaryList().size

    /** 首阶与末阶名：进度条两端文案直取，避免硬编码工序名。 */
    fun firstStageName(): String = JoineryStepCatalog.nameOf(JoineryStepCatalog.STAGE_RAW)

    /** 末阶名：完工口径文案直取。 */
    fun lastStageName(): String = JoineryStepCatalog.nameOf(JoineryStepCatalog.STAGE_LACQUER)
}
