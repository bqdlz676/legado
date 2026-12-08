package io.legado.app.core.host.dyebathstep

/**
 * 浸染分阶 Host：按累计浸染次数落阶。
 * 归属口径：四条边界值一律归高阶——次数恰好达到边界，说明该阶已完成首次有效浸染，
 * 归高阶可避免同一批布在相邻两阶间反复横跳，台账按"满几进几"计数。
 */
class DyebathstepHost {

    /** 主入口：传入累计浸染次数（Double 兼容脏值测试）；脏值与负数先拦在前，确定返回落阶结果或退化结果，不抛异常。 */
    fun classify(dips: Double): StepResult {
        // 脏值先拦：NaN/Inf 比较结果不可信，必须排在大小判断之前
        if (dips.isNaN() || !dips.isFinite()) {
            return dirtyResult()
        }
        // 负数属于计数方向错误，不落入任何工艺阶
        if (dips < 0.0) {
            return invalidResult(StepCode.NEGATIVE, "浸染次数为负")
        }

        val stage = stageOf(dips)
        val boundaryHit = StepBoundaries.isBoundary(dips)

        return StepResult(
            stage = stage,
            tier = stage.tier,
            dips = dips,
            boundaryHit = boundaryHit,
            errorCode = StepCode.OK,
            note = stage.label
        )
    }

    /** 整数次数重载：工艺台账里次数恒为整数，直接收 Int 少转一层 */
    fun classify(dips: Int): StepResult {
        return classify(dips.toDouble())
    }

    /**
     * 落阶内核：区间上界排他、下界含边界，等价于边界归高阶。
     * 适用条件：入参已排除脏值与负数；传入 0 归制靛。
     */
    private fun stageOf(dips: Double): DyeStage {
        return when {
            // 未满 1 次：布还没下缸，停在制靛备料阶段
            dips < BOUNDARY_BUILDING -> DyeStage.INDIGO_MAKING
            // 满 1 次未满 3 次：建缸试缸档
            dips < BOUNDARY_FIRST -> DyeStage.VAT_BUILDING
            // 满 3 次未满 6 次：初染短染档
            dips < BOUNDARY_REDYE -> DyeStage.FIRST_DYE
            // 满 6 次未满 11 次：复染常染档
            dips < BOUNDARY_FIXING -> DyeStage.RE_DYE
            // 满 11 次及以上：固色深染档
            else -> DyeStage.FIXING
        }
    }

    /** 脏值退化结果：阶位默认制靛，不标边界命中 */
    private fun dirtyResult(): StepResult {
        return StepResult(
            stage = DyeStage.INDIGO_MAKING,
            tier = DyeStage.INDIGO_MAKING.tier,
            dips = 0.0,
            boundaryHit = false,
            errorCode = StepCode.DIRTY_FLOAT,
            note = "次数含 NaN 或无穷，已退化"
        )
    }

    /** 非法入参退化结果：码与提示由调用方给，次数字段回 0 */
    private fun invalidResult(code: Int, note: String): StepResult {
        return StepResult(
            stage = DyeStage.INDIGO_MAKING,
            tier = DyeStage.INDIGO_MAKING.tier,
            dips = 0.0,
            boundaryHit = false,
            errorCode = code,
            note = note
        )
    }

    /** 边界命中反查：给定次数是否压在阶位边界上，供排程提示用 */
    fun isBoundary(dips: Double): Boolean {
        if (dips.isNaN() || !dips.isFinite() || dips < 0.0) return false
        return StepBoundaries.isBoundary(dips)
    }

    /** 停歇建议 = 浸染次数 × 单次氧化停歇分钟；负次数钳到 0 */
    fun restMinutes(dips: Double): Double {
        val safe = dips.coerceAtLeast(0.0)
        return safe * REST_PER_DIP_MINUTES
    }

    /** 完整档案：落阶结果上补记停歇建议、阶序与所属区间；排程表一行取全，不必分别回查三处。 */
    fun profileOf(dips: Double): StepProfile {
        val result = classify(dips)
        val range = StepTable.ranges().firstOrNull { it.stage == result.stage }
            ?: StepTable.ranges().first()
        return StepProfile(
            result = result,
            restMinutes = restMinutes(dips),
            stageOrder = StepTable.orderOf(result.stage),
            range = range
        )
    }

    /** 下一阶提示：末阶回「已到末阶」、非法输入回空串；排程表拿不到 null 也不会越枚举取下一阶。 */
    fun nextStageLabel(dips: Double): String {
        val result = classify(dips)
        if (result.errorCode != StepCode.OK) return ""
        val order = StepTable.orderOf(result.stage)
        val next = DyeStage.values().getOrNull(order + 1) ?: return "已到末阶"
        return next.label
    }

    /** 是否末阶：固色之后不再进阶，排程到此收尾 */
    fun isLastStage(stage: DyeStage): Boolean {
        return stage == DyeStage.FIXING
    }

    /** 阶位描述反查：工艺说明文案与枚举标签分开维护，批注栏直接取用而不在现场拼句。 */
    fun describe(stage: DyeStage): String {
        return StepTable.describe(stage)
    }

    /** 氧化轮次：每浸一次对应一轮出缸氧化；次数取整计轮，小数浸染进度不凑整轮。 */
    fun oxidationRounds(dips: Double): Int {
        // 非有限值（NaN/±Inf）按无计：Inf 不能饱和成 Int.MAX 当轮次返回。
        if (!dips.isFinite()) return 0
        return dips.coerceAtLeast(0.0).toInt()
    }

    /** 阶位标签反查：枚举标签直取，避免外部拼文案 */
    fun stageLabel(stage: DyeStage): String = stage.label

    /** 阶位区间反查：给定阶位取上下界；无上界（固色）回 null，排程标注边界时不伪造上界值。 */
    fun rangeOf(stage: DyeStage): StageRange? {
        return StepTable.ranges().firstOrNull { it.stage == stage }
    }

    /** 工序提示：当前阶与下一阶配成一对；末阶下一阶为空串，提示行不悬空引用下一阶。 */
    fun hintOf(dips: Double): StepHint {
        val result = classify(dips)
        return StepHint(current = result.stage.label, next = nextStageLabel(dips))
    }
}
