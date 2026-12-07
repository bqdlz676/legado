package io.legado.app.core.host.tunebore

/**
 * 陶哨分阶主机：壁厚落阶、工序推进与余量判断。
 * 边界归属写死：半开区间左闭右开，恰在边界值归入较厚（工序靠前）一档。
 * 理由：临界件壁厚尚未减到下一档要求，留在厚档可避免提前钻孔或入窑造成报废；
 * 例如 2.0 mm 归开音孔，不归入窑。
 */
class TuneBoreHost {

    /** 主入口：带备忘的入参直接透传厚度落阶。 */
    fun classify(input: BoreInput): StageResult {
        return classifyThickness(input.wallThicknessMm)
    }

    /**
     * 落阶主逻辑。
     * 先做有限性与正负校验，再按四边界分段；非法结果 stage 置 null，
     * 但返回对象本身确定，上层可安全读取 code 与 advice。
     */
    fun classifyThickness(t: Double): StageResult {
        if (!t.isFinite()) {
            return StageResult(
                code = StageCode.WALL_NAN,
                stage = null,
                wallMm = t,
                lowerBound = 0.0,
                upperBound = 0.0,
                nextStage = null,
                advice = "壁厚不是有限数，需复测坯件"
            )
        }
        if (t < 0.0) {
            return StageResult(
                code = StageCode.WALL_NEGATIVE,
                stage = null,
                wallMm = t,
                lowerBound = 0.0,
                upperBound = 0.0,
                nextStage = null,
                advice = "壁厚为负，量尺读数有误"
            )
        }
        if (t > BoreBounds.ABSOLUTE_MAX_MM) {
            return StageResult(
                code = StageCode.WALL_HIGH,
                stage = null,
                wallMm = t,
                lowerBound = 0.0,
                upperBound = 0.0,
                nextStage = null,
                advice = "壁厚超过陶哨料上限，先归粗料处理"
            )
        }
        val stage = bandFor(t)
        val bounds = boundsFor(stage)
        val next = stage.next()
        return StageResult(
            code = StageCode.OK,
            stage = stage,
            wallMm = t,
            lowerBound = bounds.first,
            upperBound = bounds.second,
            nextStage = next,
            advice = adviceFor(stage)
        )
    }

    /**
     * 按壁厚选档。判定顺序从厚到薄，命中即返回，
     * 保证边界值落入先匹配到的厚档分支。
     */
    private fun bandFor(t: Double): Stage {
        return when {
            t >= BoreBounds.EDGE_BORE -> Stage.BLANK
            t >= BoreBounds.EDGE_MOUTH -> Stage.BORE
            t >= BoreBounds.EDGE_HOLE -> Stage.MOUTH
            t >= BoreBounds.EDGE_FIRING -> Stage.HOLE
            else -> Stage.FIRING
        }
    }

    /** 各档厚度区间：左闭右开；制坯上界记无穷，入窑下界记零。 */
    private fun boundsFor(stage: Stage): Pair<Double, Double> {
        return when (stage) {
            Stage.BLANK -> Pair(BoreBounds.EDGE_BORE, Double.POSITIVE_INFINITY)
            Stage.BORE -> Pair(BoreBounds.EDGE_MOUTH, BoreBounds.EDGE_BORE)
            Stage.MOUTH -> Pair(BoreBounds.EDGE_HOLE, BoreBounds.EDGE_MOUTH)
            Stage.HOLE -> Pair(BoreBounds.EDGE_FIRING, BoreBounds.EDGE_HOLE)
            Stage.FIRING -> Pair(0.0, BoreBounds.EDGE_FIRING)
        }
    }

    /** 工序提示语：与枚举描述对应，便于现场照做。 */
    private fun adviceFor(stage: Stage): String {
        return when (stage) {
            Stage.BLANK -> "先成团醒泥，再定腔体位置"
            Stage.BORE -> "掏腔留足哨口余量，左右壁厚对称"
            Stage.MOUTH -> "修挖哨口，继续把腔壁修薄"
            Stage.HOLE -> "壁厚接近成品，放线定位音孔"
            Stage.FIRING -> "壁厚达标，晾干后入窑"
        }
    }

    /** 工序推进：末道工序返回 null，调用方需判空。 */
    fun advance(stage: Stage): Stage? {
        return stage.next()
    }

    /**
     * 距下一道工序还需减薄的毫米数。
     * 口径：当前壁厚减去下一档上界；已低于该边界则记零；
     * 末道工序无量可减，返回零。减薄量为负兜底零，不输出反向下料建议。
     */
    fun reductionToNext(stage: Stage, currentMm: Double): Double {
        val target = when (stage) {
            Stage.BLANK -> BoreBounds.EDGE_BORE
            Stage.BORE -> BoreBounds.EDGE_MOUTH
            Stage.MOUTH -> BoreBounds.EDGE_HOLE
            Stage.HOLE -> BoreBounds.EDGE_FIRING
            Stage.FIRING -> return 0.0
        }
        val gap = currentMm - target
        return if (gap > 0.0) gap else 0.0
    }

    /** 工序先后比较：返回 -1/0/1，便于排序与批量对齐。 */
    fun order(a: Stage, b: Stage): Int {
        return when {
            a.index < b.index -> -1
            a.index > b.index -> 1
            else -> 0
        }
    }

    /** 错误码中文释义，供注记与断言复用。 */
    fun describeCode(code: StageCode): String {
        return when (code) {
            StageCode.OK -> "合法落阶"
            StageCode.WALL_NAN -> "壁厚非有限数"
            StageCode.WALL_NEGATIVE -> "壁厚为负"
            StageCode.WALL_HIGH -> "壁厚超过上限"
        }
    }

    /** 对外暴露某道工序的厚度区间，口径与内部落阶表完全一致。 */
    fun bandBounds(stage: Stage): StageBand {
        val bounds = boundsFor(stage)
        return StageBand(stage, bounds.first, bounds.second)
    }

    /** 是否已到入窑工序；非法结果直接判否，不读 stage 空值。 */
    fun isReadyToFire(result: StageResult): Boolean {
        if (!result.ok) {
            return false
        }
        return result.stage?.finished ?: false
    }

    /**
     * 工序进度比：工序序号除以总步数减一，末道为 1。
     * 适用条件：只做横向进度展示，不代表壁厚达标程度。
     */
    fun progressRatio(stage: Stage): Double {
        val last = Stage.entries.size - 1
        if (last <= 0) {
            return 0.0
        }
        return stage.index.toDouble() / last.toDouble()
    }

    /**
     * 两次测量壁厚趋势：减薄 / 增厚 / 持平。
     * 容差 0.05 mm，避免测量抖动被误判为往复修坯。
     */
    fun trend(currentMm: Double, previousMm: Double): String {
        if (!currentMm.isFinite() || !previousMm.isFinite()) {
            return "测量无效"
        }
        val delta = currentMm - previousMm
        val tolerance = 0.05
        return when {
            delta < -tolerance -> "减薄"
            delta > tolerance -> "增厚"
            else -> "持平"
        }
    }

    /** 成品厚度带判定：落入 1.5–2.5 mm 才允许入窑，区间左闭右闭。 */
    fun finishedBandOk(wallMm: Double): Boolean {
        if (!wallMm.isFinite()) {
            return false
        }
        return wallMm >= BoreBounds.FINISHED_MIN_MM && wallMm <= BoreBounds.FINISHED_MAX_MM
    }

    /** 批量落阶：逐条独立判定，不提前短路，保留全部原始结果。 */
    fun classifyAll(inputs: List<BoreInput>): List<StageResult> {
        return inputs.map { classify(it) }
    }
}
