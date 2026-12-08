package io.legado.app.core.host.rollcrushstep

/**
 * 碾粉分阶落档入口。
 * 职责：按工序布尔位判定当前所处阶位；按目数判定粉末细度档；
 * 并提供阶位推进、顺序比较、工序进度与工时估算等派生注记。
 * 约定：非法目数（NaN、负值）回退粗粉档并注明，不抛异常。
 */
class RollcrushstepHost {

    /** 主入口：一次给出阶位与细度档，上下界与归属说明随结果回写。 */
    fun classify(input: RollcrushstepInput): RollcrushstepResult {
        val stage = stageOf(input.cleaned, input.loaded, input.coarseDone, input.fineDone)
        val grade = gradeOf(input.meshCount)
        return RollcrushstepResult(
            stage = stage,
            grade = grade.grade,
            lowerMesh = grade.lower,
            upperMesh = grade.upper,
            boundaryNote = grade.note
        )
    }

    /**
     * 工序阶位判定：按净槽 → 投料 → 粗碾 → 细碾 → 过筛的顺序逐级放行。
     * 前一步未完成时，布尔位即使后置为 true 也不越级，避免台账把返工误记成过筛。
     */
    private fun stageOf(cleaned: Boolean, loaded: Boolean, coarseDone: Boolean, fineDone: Boolean): MillStage {
        if (!cleaned) return MillStage.CLEAN
        if (!loaded) return MillStage.LOAD
        if (!coarseDone) return MillStage.COARSE
        if (!fineDone) return MillStage.FINE
        return MillStage.SIFT
    }

    /** 细度落档结果内部载体：档级、目数上下界、边界说明。 */
    private data class GradeBucket(val grade: PowderGrade, val lower: Double, val upper: Double, val note: String)

    /**
     * 目数落档规则（边界值归属写死：归入高阶，即更细一档）。
     * 理由：目数代表可通过的筛网号，粉体一旦达到边界目数即证明能通过该号筛，
     * 按"可通过即入档"归入高阶，可避免同一批次在两档临界值之间反复漂移。
     * 具体归属：40 目整归中粉，80 目整归细粉，120 目整归极细粉。
     */
    private fun gradeOf(mesh: Double): GradeBucket {
        // 非法目数兜底：非有限（NaN/±Inf）或负值不参与区间比较，按粗粉留档，注记标明待复核。
        if (!mesh.isFinite() || mesh < 0.0) {
            return GradeBucket(
                grade = PowderGrade.COARSE,
                lower = 0.0,
                upper = RollcrushstepBounds.MESH_COARSE_MAX,
                note = "目数非法，按粗粉兜底待复核"
            )
        }
        when {
            mesh < RollcrushstepBounds.MESH_COARSE_MAX -> return GradeBucket(
                PowderGrade.COARSE, 0.0, RollcrushstepBounds.MESH_COARSE_MAX,
                "40 目以下为粗粉"
            )
            mesh < RollcrushstepBounds.MESH_MEDIUM_MAX -> return GradeBucket(
                PowderGrade.MEDIUM, RollcrushstepBounds.MESH_COARSE_MAX, RollcrushstepBounds.MESH_MEDIUM_MAX,
                "40 目整归中粉（高阶归属）"
            )
            mesh < RollcrushstepBounds.MESH_FINE_MAX -> return GradeBucket(
                PowderGrade.FINE, RollcrushstepBounds.MESH_MEDIUM_MAX, RollcrushstepBounds.MESH_FINE_MAX,
                "80 目整归细粉（高阶归属）"
            )
            else -> return GradeBucket(
                PowderGrade.ULTRA_FINE, RollcrushstepBounds.MESH_FINE_MAX, Double.POSITIVE_INFINITY,
                "120 目整归极细粉（高阶归属）"
            )
        }
    }

    /** 供汇总层复用的阶位顺序：台账按此顺序排列五阶，不随枚举反射顺序漂移。 */
    fun stageOrder(): List<MillStage> = listOf(
        MillStage.CLEAN, MillStage.LOAD, MillStage.COARSE, MillStage.FINE, MillStage.SIFT
    )

    /** 供汇总层复用的档级顺序：由粗到细。 */
    fun gradeOrder(): List<PowderGrade> = listOf(
        PowderGrade.COARSE, PowderGrade.MEDIUM, PowderGrade.FINE, PowderGrade.ULTRA_FINE
    )

    /**
     * 阶位推进：返回当前阶的下一道工序；已到过筛则停在 SIFT，不虚构第六阶。
     * 用于台账提示"下一步该做什么"，推进方向只沿 stageOrder 向后。
     */
    fun nextStage(current: MillStage): MillStage {
        val order = stageOrder()
        val index = order.indexOf(current)
        if (index < 0 || index == order.size - 1) return MillStage.SIFT
        return order[index + 1]
    }

    /** 阶位先后比较：a 早于 b 返回负，同阶返回 0，晚于返回正；顺序以 stageOrder 为准。 */
    fun compareStage(a: MillStage, b: MillStage): Int {
        return stageOrder().indexOf(a).compareTo(stageOrder().indexOf(b))
    }

    /** 阶位中文名：随工序记录回写固定称谓，避免台账各处自造别名。 */
    fun stageLabel(stage: MillStage): String = when (stage) {
        MillStage.CLEAN -> "净槽"
        MillStage.LOAD -> "投料"
        MillStage.COARSE -> "粗碾"
        MillStage.FINE -> "细碾"
        MillStage.SIFT -> "过筛"
    }

    /** 档级工艺说明：随落档结果回写一句口径，便于注记表直接展示。 */
    fun gradeDescription(grade: PowderGrade): String = when (grade) {
        PowderGrade.COARSE -> "粗粉：颗粒较粗，宜煎剂料末"
        PowderGrade.MEDIUM -> "中粉：颗粒均匀，宜散剂打底"
        PowderGrade.FINE -> "细粉：手感细腻，宜丸剂裹合"
        PowderGrade.ULTRA_FINE -> "极细粉：过细筛，宜冲服与外敷"
    }

    /**
     * 工序进度：按五阶顺序下标折算推进比例，SIFT 记 1.0。
     * 比例只描述工序走到哪一步，不代表粉体细度达标，二者在本包口径里分开记。
     */
    fun progressOf(stage: MillStage): StageProgress {
        val order = stageOrder()
        val index = order.indexOf(stage).coerceAtLeast(0)
        val ratio = index.toDouble() / (RollcrushstepBounds.STAGE_COUNT - 1)
        return StageProgress(stage = stage, stageIndex = index, progressRatio = ratio)
    }

    /**
     * 单阶工时估算：以基础工时按阶位加权，粗碾、细碾占主要耗时。
     * 权重写死在本方法内并注明理由；baseMinutes 非有限或低于下限按下限兜底，避免零工时/Inf 算出脏工时。
     */
    fun estimateStageMinutes(stage: MillStage, baseMinutes: Double): Double {
        val safeBase = if (!baseMinutes.isFinite() || baseMinutes < RollcrushstepBounds.MIN_STAGE_MINUTES) {
            RollcrushstepBounds.MIN_STAGE_MINUTES
        } else {
            baseMinutes
        }
        val weight = when (stage) {
            MillStage.CLEAN -> 0.15   // 清槽耗时短，只占一成半
            MillStage.LOAD -> 0.15   // 铺料计量约占一成半
            MillStage.COARSE -> 0.30  // 破开根茎纤维，占三成
            MillStage.FINE -> 0.30   // 细碾反复推碾，占三成
            MillStage.SIFT -> 0.10   // 过筛收粉占一成
        }
        return safeBase * weight
    }

    /**
     * 距下一细度档的目数差：当前目数到上一档下限还差多少目；已达极细粉记 0。
     * 非法目数回负一作为标记，调用方先判合法性再取用差值。
     */
    fun meshGapToNextGrade(mesh: Double): Double {
        if (mesh.isNaN() || mesh < 0.0) return -1.0
        return when {
            mesh < RollcrushstepBounds.MESH_COARSE_MAX -> RollcrushstepBounds.MESH_COARSE_MAX - mesh
            mesh < RollcrushstepBounds.MESH_MEDIUM_MAX -> RollcrushstepBounds.MESH_MEDIUM_MAX - mesh
            mesh < RollcrushstepBounds.MESH_FINE_MAX -> RollcrushstepBounds.MESH_FINE_MAX - mesh
            else -> 0.0
        }
    }

    /** 档级先后判断：target 是否不比 current 粗（同档或更细），用于复核升级路径。 */
    fun isGradeAtLeast(target: PowderGrade, current: PowderGrade): Boolean {
        return gradeOrder().indexOf(target) >= gradeOrder().indexOf(current)
    }

    /**
     * 工序一致性检查：布尔位出现"后置已完成、前置未完成"的矛盾时给出条目。
     * 返回空列表表示工序链自洽；条目按净槽、投料、粗碾、细碾顺序排列。
     */
    fun consistencyIssues(input: RollcrushstepInput): List<String> {
        val issues = mutableListOf<String>()
        if (!input.cleaned && input.loaded) issues.add("未净槽却已投料，工序链矛盾")
        if (!input.loaded && input.coarseDone) issues.add("未投料却记粗碾完成，工序链矛盾")
        if (!input.coarseDone && input.fineDone) issues.add("粗碾未完却记细碾完成，工序链矛盾")
        if (input.meshCount.isNaN()) issues.add("目数缺失，细度档按粗粉兜底待复核")
        return issues
    }
}
