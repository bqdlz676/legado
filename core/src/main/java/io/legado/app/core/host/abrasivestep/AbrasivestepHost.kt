package io.legado.app.core.host.abrasivestep

/**
 * 琢磨分阶 Host。
 * 为什么这样判：磨料粒径越粗（数值越大）工序越靠前，五阶由粗到细依次下排，
 * 四道边界把粒径轴切成五段；判断从粗到细短路匹配，命中即落阶。
 * 适用条件：粒径非负、非 NaN、不超上限；越界返回错误码，不抛异常。
 */
class AbrasivestepHost {

    /**
     * 按粒径落阶。
     * 边界归属写死：恰在 B1/B2/B3/B4 上的值归入较粗（工序靠前）一档。
     * 理由：临界粒径若判入细档，粗颗粒会划伤已琢面；反过来细料暂留粗档
     * 仍可下一刀修正，故宁粗勿细，边界值向上一档（粗档）归并。
     */
    fun classify(gritUm: Double): AbrasivestepResult {
        // NaN 最先拦下：NaN 与任何值比较都为 false，会误落到上蜡档，必须先排除
        if (gritUm.isNaN()) {
            return fail(AbrasivestepError.INPUT_NAN, "粒径为 NaN")
        }
        // 负粒径物理不成立，直接兜底，不参与分段比较
        if (gritUm < 0.0) {
            return fail(AbrasivestepError.NEGATIVE, "粒径为负")
        }
        // 超上限视为异常粗料；不放宽进开料档，防止脏数据污染工序统计
        if (gritUm > AbrasivestepBoundaries.MAX_GRIT) {
            return fail(AbrasivestepError.OUT_OF_RANGE, "粒径超出合法上限")
        }

        // 从粗到细短路匹配：>=B1 开料，否则 >=B2 粗琢，依此类推，
        // 边界值因使用 >= 而归入当前较粗档，与上方归属规则一致。
        return when {
            gritUm >= AbrasivestepBoundaries.B1 ->
                success(Abrasivestage.ROUGH_CUT, gritUm, AbrasivestepBoundaries.B1)
            gritUm >= AbrasivestepBoundaries.B2 ->
                success(Abrasivestage.COARSE_GRIND, gritUm, AbrasivestepBoundaries.B2)
            gritUm >= AbrasivestepBoundaries.B3 ->
                success(Abrasivestage.FINE_GRIND, gritUm, AbrasivestepBoundaries.B3)
            gritUm >= AbrasivestepBoundaries.B4 ->
                success(Abrasivestage.POLISH, gritUm, AbrasivestepBoundaries.B4)
            else ->
                success(Abrasivestage.WAX, gritUm, 0.0)
        }
    }

    /** 统计一批粒径分别落在哪一阶；非法料不计入任何工序档。 */
    fun tally(gritList: List<Double>): Map<Int, Int> {
        // 初始化五档计数为零，保证空列表也返回结构完整的映射
        val counts = Abrasivestage.entries.associate { it.index to 0 }.toMutableMap()
        gritList.forEach { grit ->
            val r = classify(grit)
            if (r.ok) {
                counts[r.stageIndex] = (counts[r.stageIndex] ?: 0) + 1
            }
        }
        return counts
    }

    /** 下一阶（更细）：上蜡已是末阶，返回 null；阶序非法返回 null。 */
    fun nextStage(stageIndex: Int): Abrasivestage? =
        Abrasivestage.byIndex(stageIndex + 1)

    /** 上一阶（更粗）：开料已是首阶，返回 null；阶序非法返回 null。 */
    fun previousStage(stageIndex: Int): Abrasivestage? =
        Abrasivestage.byIndex(stageIndex - 1)

    /**
     * 比较两料粗细：粒径大者更粗。
     * 为什么先判非有限：NaN/±Inf 比较不可靠，若不排除会把脏料误判为不粗；
     * 任一为非有限（NaN/±Inf）或负值返回 false，交由 classify 兜底。
     */
    fun isCoarser(gritA: Double, gritB: Double): Boolean {
        if (!gritA.isFinite() || !gritB.isFinite() || gritA < 0.0 || gritB < 0.0) return false
        return gritA > gritB
    }

    /** 取某阶的粒径区间描述；委托给 Model 指南表，Host 不另存文案。 */
    fun rangeText(stageIndex: Int): String =
        AbrasivestepStageGuide.rangeOf(stageIndex)

    /**
     * 距哪道边界最近：返回 B1–B4 中与粒径差值最小者。
     * 为什么需要：临界料复核时先看贴近哪道边界，辅助判断是否换磨料；
     * 非法粒径返回 0，不参与距离比较。
     */
    fun nearestBoundary(gritUm: Double): Double {
        if (gritUm.isNaN() || gritUm < 0.0) return 0.0
        val boundaries = boundaryList()
        return boundaries.minByOrNull { kotlin.math.abs(it - gritUm) } ?: 0.0
    }

    /**
     * 逐件落阶序：返回与入参等长的阶序列，非法料记 0。
     * 为什么保序映射：序列位置与入参一一对应，便于按原始槽位核对哪一件落了哪一阶。
     */
    fun progression(gritList: List<Double>): List<Int> =
        gritList.map { classify(it).stageIndex }

    /**
     * 判断工序是否由粗到细推进：阶序应非降（1→5 方向）。
     * 为什么这样判：琢磨流程不可由细退回粗，序列出现阶序回落即视为逆序；
     * 非法料记 0 会拉低序列，故先过滤非法件再比较。
     */
    fun isCoarseToFine(gritList: List<Double>): Boolean {
        val stages = gritList.map { classify(it) }.filter { it.ok }.map { it.stageIndex }
        return stages.zipWithNext().all { (a, b) -> b >= a }
    }

    /** 取阶序对应中文标签；阶序非法返回空串，不抛异常。 */
    fun stageLabel(stageIndex: Int): String =
        Abrasivestage.byIndex(stageIndex)?.label ?: ""

    /**
     * 取某阶的工序目的描述；阶序非法返回空串。
     * 为什么标签与目的分开取：标签用于落榜短名，目的用于工序说明，两处复用同一枚举源。
     */
    fun purposeOf(stageIndex: Int): String =
        Abrasivestage.byIndex(stageIndex)?.purpose ?: ""

    /** 四道边界由粗到细排成列表：供上层绘制粒径轴，顺序固定不改。 */
    fun boundaryList(): List<Double> = listOf(
        AbrasivestepBoundaries.B1,
        AbrasivestepBoundaries.B2,
        AbrasivestepBoundaries.B3,
        AbrasivestepBoundaries.B4
    )

    /**
     * 命中第几道边界：返回 1–4 表示贴在哪道分界上，0 表示不在边界。
     * 为什么需要：等值归属测试与临界料提示需要明确边界编号；
     * 比较用容差 1e-9，避免浮点误差把边界值判成区间内。
     */
    fun boundaryIndex(gritUm: Double): Int {
        if (gritUm.isNaN() || gritUm < 0.0) return 0
        boundaryList().forEachIndexed { index, boundary ->
            if (kotlin.math.abs(gritUm - boundary) <= 1e-9) return index + 1
        }
        return 0
    }

    /** 批量落阶：返回与入参等长的结果列表，逐件独立兜底，互不影响。 */
    fun classifyAll(gritList: List<Double>): List<AbrasivestepResult> =
        gritList.map { classify(it) }

    /**
     * 工序档总数：五阶固定，供上层校验档位结构是否完整。
     * 为什么从枚举取值：档数随枚举增减，不在 Host 另写常量，避免两处档数口径漂移。
     */
    fun stageTotal(): Int = Abrasivestage.entries.size

    /** 是否首阶（开料）：流程起点判定；非法阶序记 false。 */
    fun isFirstStage(stageIndex: Int): Boolean = stageIndex == Abrasivestage.ROUGH_CUT.index

    /** 是否末阶（上蜡）：流程终点判定；非法阶序记 false。 */
    fun isLastStage(stageIndex: Int): Boolean = stageIndex == Abrasivestage.WAX.index

    /**
     * 五阶目的文案列表：按阶序排列，供工序说明整段展示。
     * 为什么整段一次取出：流程说明按固定阶序展开，逐条查表会打乱相邻工序顺序。
     */
    fun stagePurposeList(): List<String> =
        Abrasivestage.entries.map { "${it.label}：${it.purpose}" }

    /** 粒径计量单位：全单统一微米，供展示文案拼接，不另作换算。 */
    fun gritUnit(): String = "µm"

    /**
     * 边界道数：四道分界固定，供校验边界表是否完整。
     * 为什么与边界列表同源：道数由列表长度得出，边界增减时计数自动跟随，不另维护。
     */
    fun boundaryCount(): Int = boundaryList().size

    /**
     * 结果一句话描述：拼上阶序标签与粒径区间，供日志或列表展示。
     * 失败结果返回错误文案，不拼区间，避免把非法料描述成正常工序。
     */
    fun describe(result: AbrasivestepResult): String {
        if (!result.ok) return AbrasivestepErrorGuide.messageOf(result.errorCode)
        val range = rangeText(result.stageIndex)
        return "${result.stageLabel}（${range}）"
    }

    /** 构造成功结果：命中边界记录具体分界值，供测试核对等值归属。 */
    private fun success(
        stage: Abrasivestage,
        gritUm: Double,
        hitBoundary: Double
    ): AbrasivestepResult = AbrasivestepResult(
        ok = true,
        errorCode = AbrasivestepError.OK,
        stageIndex = stage.index,
        stageLabel = stage.label,
        gritMicrometers = gritUm,
        hitBoundary = hitBoundary
    )

    /** 构造失败结果：阶序记 0，标签记兜底文案，字段非空。 */
    private fun fail(code: Int, message: String): AbrasivestepResult = AbrasivestepResult(
        ok = false,
        errorCode = code,
        stageIndex = 0,
        stageLabel = message,
        gritMicrometers = 0.0,
        hitBoundary = 0.0
    )
}
