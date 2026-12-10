package io.legado.app.core.host.paperpastestep

/**
 * 糊纸分阶 Host：纸层数 → 工艺阶次 + 厚度档位。
 * 全部判定为纯映射，非法层数（负、超上限）按最接近的阶次兜底，禁止抛异常。
 */
class PaperPasteStepHost {

    /**
     * 按纸层数落阶。
     *
     * 阶次映射（边界归低阶）：
     *  ≤0   破篾（未上纸）
     *  1–2  扎架（2 为边界，归扎架）
     *  3–4  糊纸（4 为边界，归糊纸）
     *  5–6  描彩（6 为边界，归描彩）
     *  ≥7   上烛
     */
    fun classify(layers: Int): StepResult {
        val stage = stageOf(layers)
        val tier = tierOf(layers)
        val onBoundary = layers == STEP_BOUNDARY_FRAME ||
            layers == STEP_BOUNDARY_PASTE ||
            layers == STEP_BOUNDARY_PAINT

        return StepResult(
            layers = layers,
            stage = stage,
            tier = tier,
            onBoundary = onBoundary,
            boundaryRule = StepResult.RULE_BOUNDARY_LOW
        )
    }

    /**
     * 阶次判定：先按低阶区间向上收拢。
     * 负层数与零层同归破篾：此时连篾都未上纸，不存在糊纸档位。
     */
    private fun stageOf(layers: Int): PasteStep {
        return when {
            layers <= STEP_LAYERS_MIN -> PasteStep.SPLIT
            layers <= STEP_BOUNDARY_FRAME -> PasteStep.FRAME
            layers <= STEP_BOUNDARY_PASTE -> PasteStep.PASTE
            layers <= STEP_BOUNDARY_PAINT -> PasteStep.PAINT
            else -> PasteStep.CANDLE
        }
    }

    /**
     * 档位判定：与阶次口径对齐但独立成档。
     * 1 薄面、2 加固、3–4 夹光、≥5 厚壁；≤0 为 NONE。
     */
    private fun tierOf(layers: Int): PaperTier {
        return when {
            PaperTier.NONE.contains(layers) -> PaperTier.NONE
            PaperTier.THIN.contains(layers) -> PaperTier.THIN
            PaperTier.REINFORCE.contains(layers) -> PaperTier.REINFORCE
            PaperTier.GLARE.contains(layers) -> PaperTier.GLARE
            else -> PaperTier.THICK
        }
    }

    /** 批量分阶，保持入参顺序，纯函数可幂等复算。 */
    fun classifyAll(layersList: List<Int>): List<StepResult> {
        return layersList.map { classify(it) }
    }

    /**
     * 是否超出工艺标定点：层数大于 STEP_LAYERS_MAX。
     * 超范围仍给兜底阶次，但在汇总里单列，避免把异常厚壁当成常规样本。
     */
    fun isOverRange(layers: Int): Boolean = layers > STEP_LAYERS_MAX

    /**
     * 阶次是否前进：从旧层数到新层数，阶次编号是否变大。
     * 用于工序跟踪；同阶或倒退都返回 false，跨阶一次只认前进。
     */
    fun advanced(fromLayers: Int, toLayers: Int): Boolean {
        return classify(toLayers).stage.index > classify(fromLayers).stage.index
    }

    /**
     * 两盏灯谁更接近上烛：按阶次编号比较，编号大者更靠后。
     * 同阶时不比层数先后，档位差异由档位口径另行表达。
     */
    fun laterStage(a: StepResult, b: StepResult): StepResult {
        return if (a.stage.index >= b.stage.index) a else b
    }

    /**
     * 边界表：三道边界值及其两侧阶次，验收可逐条对照归属。
     * 边界值本身归低阶（below），跨过该值才进入高阶（above）。
     */
    fun boundaryTable(): List<StepBoundary> {
        return listOf(
            StepBoundary(STEP_BOUNDARY_FRAME, PasteStep.FRAME, PasteStep.PASTE),
            StepBoundary(STEP_BOUNDARY_PASTE, PasteStep.PASTE, PasteStep.PAINT),
            StepBoundary(STEP_BOUNDARY_PAINT, PasteStep.PAINT, PasteStep.CANDLE)
        )
    }

    /**
     * 工序推进计划：从当前层数落阶，列出后续剩余阶次。
     * 已到上烛阶时 next 为 null、remaining 为空、done 为 true。
     */
    fun plan(layers: Int): StagePlan {
        val current = classify(layers).stage
        val order = PasteStep.entries
        val remaining = order.filter { it.index > current.index }
        val next = remaining.firstOrNull()
        return StagePlan(
            current = current,
            next = next,
            remaining = remaining,
            done = remaining.isEmpty()
        )
    }

    /** 某阶典型层数：排产参考；查不到时回落该阶下界，保证返回确定值。 */
    fun suggestLayers(stage: PasteStep): Int {
        return STAGE_TYPICAL_LAYERS[stage] ?: stage.index
    }

    /** 下一阶次：已到最后一阶返回 null，由调用方兜底，不抛异常。 */
    fun nextStage(layers: Int): PasteStep? = plan(layers).next

    /** 工序先后全表：按编号升序，供进度条与流转图直接取用。 */
    fun flowOrder(): List<PasteStep> = PasteStep.entries.sortedBy { it.index }

    /**
     * 两阶之间相隔几道：编号差的绝对值。
     * 用于衡量进度差距；同阶相隔零，不跨阶次口径做加权。
     */
    fun gapBetween(a: PasteStep, b: PasteStep): Int = kotlin.math.abs(a.index - b.index)

    /**
     * 层数是否达到某阶起步线：达到即归入该阶或更高阶。
     * 起步线取该阶边界值，与落阶判定口径一致，避免两处阈值漂移。
     */
    fun reachedStage(layers: Int, stage: PasteStep): Boolean {
        return classify(layers).stage.index >= stage.index
    }

    /** 工序信息全表：按工序先后排列，供工序卡成表。 */
    fun stageInfos(): List<StageInfo> {
        return flowOrder().map { stage ->
            StageInfo(
                stage = stage,
                typicalLayers = suggestLayers(stage),
                summary = STAGE_SUMMARIES[stage] ?: ""
            )
        }
    }

    /**
     * 某阶对应的层数闭区间：与落阶映射同口径。
     * 破篾为 ≤0，上烛为 ≥7，其余取相邻边界之间。
     */
    fun layerRangeOf(stage: PasteStep): IntRange = when (stage) {
        PasteStep.SPLIT -> Int.MIN_VALUE..0
        PasteStep.FRAME -> 1..STEP_BOUNDARY_FRAME
        PasteStep.PASTE -> (STEP_BOUNDARY_FRAME + 1)..STEP_BOUNDARY_PASTE
        PasteStep.PAINT -> (STEP_BOUNDARY_PASTE + 1)..STEP_BOUNDARY_PAINT
        PasteStep.CANDLE -> (STEP_BOUNDARY_PAINT + 1)..Int.MAX_VALUE
    }

    /** 档位厚度次序编号：薄面到厚壁递增，供厚度排序对照。 */
    fun tierRank(tier: PaperTier): Int = when (tier) {
        PaperTier.NONE -> 0
        PaperTier.THIN -> 1
        PaperTier.REINFORCE -> 2
        PaperTier.GLARE -> 3
        PaperTier.THICK -> 4
    }

    /**
     * 两盏灯进度比较：返回工序更靠后的一盏。
     * 同阶时并列，不按层数再分先后，保持阶次口径独立。
     */
    fun compareProgress(a: StepResult, b: StepResult): StepResult = laterStage(a, b)

    /** 是否为边界层数：与 classify 的 onBoundary 口径一致，供外部直接判。 */
    fun isBoundaryLayer(layers: Int): Boolean =
        layers == STEP_BOUNDARY_FRAME ||
            layers == STEP_BOUNDARY_PASTE ||
            layers == STEP_BOUNDARY_PAINT
}
