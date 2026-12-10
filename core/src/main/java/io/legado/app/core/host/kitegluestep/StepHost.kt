package io.legado.app.core.host.kitegluestep

/**
 * 扎糊分阶执行层。
 *
 * 分段口径（直径单位毫米，由粗到细）：
 * 1. 削竹：d ≥ 8.0
 * 2. 绑扎：5.0 ≤ d < 8.0
 * 3. 糊面：3.0 ≤ d < 5.0
 * 4. 绘彩：1.5 ≤ d < 3.0
 * 5. 调重：d < 1.5
 *
 * 边界归属（写死，不随调用方漂移）：恰等于 8.0 / 5.0 / 3.0 / 1.5 的值归入较粗一档。
 * 理由：临界直径的竹条仍带着粗料余量，先按上一道粗工序复核把关，
 * 比直接放进细工序更不容易漏削漏绑；这是工艺安全取向，不是数学取舍。
 */
class StepHost {

    /**
     * 直径落阶。
     * 校验顺序：先查 NaN（NaN 比较恒为 false，须显式拦截），再查非正，最后分段。
     * 为什么落阶收口在本方法：五段归属与四条边界的粗档归属只随本入口判定，外部不就地改直径区间，
     * 保证同一重复输入落阶一致，非法入参也落成带错误码的确定结果而不抛异常。
     */
    fun classify(params: StepParams): StepResult {
        val d = params.diameterMm
        if (!d.isFinite()) {
            return StepResult.fail(STEP_CODE_NAN, "直径非有限值（NaN / 无穷），无法落阶", params)
        }
        if (d <= 0.0) {
            return StepResult.fail(STEP_CODE_NON_POS, "直径必须为正，当前为 $d", params)
        }

        val boundary = isBoundaryValue(d)
        return when {
            d >= STEP_BOUND_TOP -> StepResult.success(params, STEP_INDEX_CUT, boundary, STEP_BOUND_TOP, StepResult.STEP_OPEN_UPPER)
            d >= STEP_BOUND_UPPER_MID -> StepResult.success(params, STEP_INDEX_BIND, boundary, STEP_BOUND_UPPER_MID, STEP_BOUND_TOP)
            d >= STEP_BOUND_LOWER_MID -> StepResult.success(params, STEP_INDEX_PASTE, boundary, STEP_BOUND_LOWER_MID, STEP_BOUND_UPPER_MID)
            d >= STEP_BOUND_FINE -> StepResult.success(params, STEP_INDEX_PAINT, boundary, STEP_BOUND_FINE, STEP_BOUND_LOWER_MID)
            else -> StepResult.success(params, STEP_INDEX_BALANCE, boundary, 0.0, STEP_BOUND_FINE)
        }
    }

    /** 便捷重载：直接传直径数值。 */
    fun classify(diameterMm: Double): StepResult {
        return classify(StepParams(diameterMm))
    }

    /** 批量分阶：逐条独立结算，单条非法不影响其他条。 */
    fun classifyBatch(paramsList: List<StepParams>): List<StepResult> {
        val out = ArrayList<StepResult>(paramsList.size)
        for (p in paramsList) {
            out.add(classify(p))
        }
        return out
    }

    /**
     * 判断是否恰好落在四条边界之一。
     * 用等值比较：边界值是本口径写死的常量，不存在浮点累积误差场景；
     * 若上游经过乘法运算得到直径，应先四舍五入到标定刻度再判边界。
     */
    fun isBoundaryValue(d: Double): Boolean {
        return d == STEP_BOUND_TOP ||
            d == STEP_BOUND_UPPER_MID ||
            d == STEP_BOUND_LOWER_MID ||
            d == STEP_BOUND_FINE
    }

    /** 取阶位中文名；阶位越界回“未定阶”，保证不抛数组越界。 */
    fun stageNameOf(stageIndex: Int): String {
        if (stageIndex < 1 || stageIndex >= STEP_NAMES.size) return "未定阶"
        return STEP_NAMES[stageIndex]
    }

    /** 校验直径是否合法（正数且非 NaN），供预检复用。 */
    fun isValidDiameter(d: Double): Boolean {
        return d.isFinite() && d > 0.0
    }

    /**
     * 段内下界（含）。返回该阶直径区间的下界；非法阶位回 0。
     * 单独暴露是为了让注记层能把“这段竹条允许多粗多细”直接写进工艺卡。
     */
    fun lowerBoundOf(stageIndex: Int): Double {
        return when (stageIndex) {
            STEP_INDEX_CUT -> STEP_BOUND_TOP
            STEP_INDEX_BIND -> STEP_BOUND_UPPER_MID
            STEP_INDEX_PASTE -> STEP_BOUND_LOWER_MID
            STEP_INDEX_PAINT -> STEP_BOUND_FINE
            STEP_INDEX_BALANCE -> 0.0
            else -> 0.0
        }
    }

    /** 段内上界（不含）；末段为开区间上界占位值。 */
    fun upperBoundOf(stageIndex: Int): Double {
        return when (stageIndex) {
            STEP_INDEX_CUT -> StepResult.STEP_OPEN_UPPER
            STEP_INDEX_BIND -> STEP_BOUND_TOP
            STEP_INDEX_PASTE -> STEP_BOUND_UPPER_MID
            STEP_INDEX_PAINT -> STEP_BOUND_LOWER_MID
            STEP_INDEX_BALANCE -> STEP_BOUND_FINE
            else -> 0.0
        }
    }

    /**
     * 两阶相邻关系：返回直径从 a 阶到 b 阶是否为由粗到细的递进。
     * 纯对照用，不改分阶口径；便于工艺卡排版时排列工序先后。
     */
    fun isForwardOrder(fromStage: Int, toStage: Int): Boolean {
        return fromStage in 1..5 && toStage in 1..5 && toStage == fromStage + 1
    }

    /** 阶位区间中文描述：把“多粗到多细”写成工艺卡可读文本。 */
    fun stageRangeDescription(stageIndex: Int): String {
        val lower = lowerBoundOf(stageIndex)
        val upper = upperBoundOf(stageIndex)
        val upperText = if (upper.isInfinite()) "以上" else "–${upper}毫米"
        return "${stageNameOf(stageIndex)}：${lower}毫米${upperText}"
    }

    /** 直径落阶中文一句话注记；不改判定口径。 */
    fun describe(diameterMm: Double): String {
        val r = classify(diameterMm)
        return "直径${r.diameterMm}毫米 → ${r.stageName}"
    }

    /**
     * 工序序列是否由粗到细递进：相邻阶位必须 +1。
     * 用于复核一批竹条的扎制顺序有没有跳阶；空序列回 true。
     */
    fun isForwardSequence(stages: List<Int>): Boolean {
        for (i in 1 until stages.size) {
            if (!isForwardOrder(stages[i - 1], stages[i])) return false
        }
        return true
    }

    /** 边界常量清单：四条直径边界，供工艺卡统一排版。 */
    fun boundaries(): List<Double> = listOf(
        STEP_BOUND_TOP,
        STEP_BOUND_UPPER_MID,
        STEP_BOUND_LOWER_MID,
        STEP_BOUND_FINE
    )
}
