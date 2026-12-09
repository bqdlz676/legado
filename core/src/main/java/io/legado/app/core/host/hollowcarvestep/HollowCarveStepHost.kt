package io.legado.app.core.host.hollowcarvestep

import kotlin.math.max

/**
 * 掏膛分阶入口（hollowcarvestep Host）。
 *
 * 落阶只看腹侧壁厚；非法入参返回占位阶与错误码，不抛异常。
 * 四档边界：40 / 25 / 12 / 6 毫米，边界值归属写死在 [resolveStage]。
 */
class HollowCarveStepHost {

    /**
     * 按壁厚落阶。
     *
     * 边界归属规则（写死）：恰等于 40.0 归选木，恰等于 25.0 归开料，
     * 恰等于 12.0 归掏膛，恰等于 6.0 归开音孔——即边界值归入壁厚更大的上一阶。
     * 理由：边界厚度处胎壁仍偏厚，若归入下一阶，会把尚未减薄的木胎判成已开膛或已打磨，
     * 造成工序跳步；厚侧判定优先，宁可多留一阶复核。判断用 >= 依次下行，自然落进厚侧区间。
     */
    fun resolveStage(wallThickness: Double): HollowCarveStepModel {
        if (!wallThickness.isFinite()) {
            return HollowCarveStepModel(
                wallThickness = wallThickness,
                stage = HollowCarveStage.UNKNOWN,
                statusCode = HollowCarveStepCode.ERR_NAN,
                statusMessage = "壁厚含 NaN 或无穷大，无法落阶"
            )
        }
        if (wallThickness < 0.0) {
            return HollowCarveStepModel(
                wallThickness = wallThickness,
                stage = HollowCarveStage.UNKNOWN,
                statusCode = HollowCarveStepCode.ERR_NEGATIVE,
                statusMessage = "壁厚不允许为负"
            )
        }
        val stage = when {
            wallThickness >= HollowCarveStage.SELECT_WOOD.lowerInclusive ->
                HollowCarveStage.SELECT_WOOD
            wallThickness >= HollowCarveStage.ROUGH_CUT.lowerInclusive ->
                HollowCarveStage.ROUGH_CUT
            wallThickness >= HollowCarveStage.HOLLOW.lowerInclusive ->
                HollowCarveStage.HOLLOW
            wallThickness >= HollowCarveStage.SOUND_HOLE.lowerInclusive ->
                HollowCarveStage.SOUND_HOLE
            else -> HollowCarveStage.POLISH
        }
        return HollowCarveStepModel(
            wallThickness = wallThickness,
            stage = stage,
            statusCode = HollowCarveStepCode.OK,
            statusMessage = ""
        )
    }

    /**
     * 由腹径与膛深反推壁厚后落阶。
     *
     * 反推式：壁厚 = (腹径 - 膛深) / 2，与形制包的腹侧单边壁厚口径一致。
     * 为什么不直接吃壁厚：工序记录常只填腹径和膛深，Host 负责统一换算。
     * 腹径非正比 ERR_DIM_INVALID；膛深超过腹径得负壁厚，按 ERR_NEGATIVE 上交。
     */
    fun resolveFromDimensions(
        bellyDiameter: Double,
        cavityDepth: Double
    ): HollowCarveStepModel {
        if (!bellyDiameter.isFinite() || !cavityDepth.isFinite()) {
            return HollowCarveStepModel(
                wallThickness = Double.NaN,
                stage = HollowCarveStage.UNKNOWN,
                statusCode = HollowCarveStepCode.ERR_NAN,
                statusMessage = "腹径或膛深含 NaN 或无穷大"
            )
        }
        if (bellyDiameter <= 0.0) {
            return HollowCarveStepModel(
                wallThickness = 0.0,
                stage = HollowCarveStage.UNKNOWN,
                statusCode = HollowCarveStepCode.ERR_DIM_INVALID,
                statusMessage = "腹径非正，无法推算壁厚"
            )
        }
        if (cavityDepth < 0.0) {
            return HollowCarveStepModel(
                wallThickness = 0.0,
                stage = HollowCarveStage.UNKNOWN,
                statusCode = HollowCarveStepCode.ERR_DIM_INVALID,
                statusMessage = "膛深不允许为负"
            )
        }
        val thickness = (bellyDiameter - cavityDepth) / 2.0
        return resolveStage(thickness)
    }

    /**
     * 判断工序推进是否合法。
     *
     * 合法路径只能按阶号 +1 单向推进：选木→开料→掏膛→开音孔→打磨。
     * 为什么禁止跳阶：跳阶意味着壁厚未逐级减薄，木胎应力未释放，容易开裂；
     * 回退到更早工序也记为不合法，除非重新验料。两阶任一未定阶时返回 false。
     */
    fun canAdvance(from: HollowCarveStage, to: HollowCarveStage): Boolean {
        if (from.code <= 0 || to.code <= 0) {
            return false
        }
        return to.code == from.code + 1
    }

    /**
     * 进入下一阶还需削去的壁厚估算（毫米）。
     *
     * 估算式：当前壁厚 - 当前阶上界。壁厚已低于上界时说明本阶余量留多了，削去量记 0，
     * 不出现负的“补料”。为什么用当前阶上界：跨过这条边界才算真正进入下一阶。
     */
    fun removalToNext(model: HollowCarveStepModel): Double {
        if (!model.isResolved) {
            return 0.0
        }
        val upper = model.stage.upperExclusive
        if (upper.isInfinite()) {
            return 0.0
        }
        return max(0.0, model.wallThickness - upper)
    }

    /**
     * 下一阶目标壁厚上界（毫米）。
     *
     * 进入下一阶意味着壁厚跌破当前阶上界，该上界即下一阶的目标控制带。
     * 已到打磨阶或入参非法返回 0，不给出无意义目标值。
     */
    fun nextStageTarget(model: HollowCarveStepModel): Double {
        if (!model.isResolved) {
            return 0.0
        }
        val nextCode = model.stage.code + 1
        val next = HollowCarveStage.values().firstOrNull { it.code == nextCode }
        return next?.lowerInclusive ?: 0.0
    }

    /**
     * 待削壁厚占当前壁厚的百分比（0..1）。
     *
     * 为什么给百分比：不同坯料绝对余量不同，占比更能看出本阶剩余工作量。
     * 当前壁厚非正返回 0，防除零；余量为负已在 removalToNext 中压到 0。
     */
    fun removalPercent(model: HollowCarveStepModel): Double {
        if (!model.isResolved || model.wallThickness <= 0.0) {
            return 0.0
        }
        val removal = removalToNext(model)
        return (removal / model.wallThickness).coerceIn(0.0, 1.0)
    }

    /**
     * 是否存在返工迹象：当前阶不是打磨，却无法按 +1 推进。
     *
     * 为什么单列：工序卡住可能是壁厚判断有误，也可能是跳阶后回退，
     * 注记里标出返工迹象，便于复核排程，而不是把卡住当成正常收尾。
     */
    fun needsRework(model: HollowCarveStepModel): Boolean {
        if (!model.isResolved) {
            return false
        }
        if (model.stage == HollowCarveStage.POLISH) {
            return false
        }
        val nextCode = model.stage.code + 1
        val next = HollowCarveStage.values().firstOrNull { it.code == nextCode }
        return next == null || !canAdvance(model.stage, next)
    }

    /**
     * 五阶工序名顺序表，供工序编排对照。
     * 顺序与枚举 code 一一对应，避免排程表手抄工序名时漏阶或串阶。
     */
    fun stageSequence(): List<String> {
        return HollowCarveStage.values().map { it.label }
    }

    /**
     * 坯料腹径预检：腹径低于成腔下限直接判维度无效。
     *
     * 为什么单列：腹径过小的料连掏膛空间都没有，不必再算壁厚落阶；
     * 预检在换算壁厚之前拦截，避免负壁厚进入分阶比较。
     */
    fun precheckBelly(bellyDiameter: Double): Boolean {
        return bellyDiameter >= MIN_BELLY_FOR_STEP
    }

    /**
     * 当前阶到下一阶的跨边界壁厚值（毫米）。
     *
     * 返回当前阶上界；选木阶上界为无穷大时返回选木/开料边界 40.0，
     * 让注记有确定数值可写。收尾阶返回 0。
     */
    fun crossingBoundary(model: HollowCarveStepModel): Double {
        if (!model.isResolved) {
            return 0.0
        }
        val upper = model.stage.upperExclusive
        return if (upper.isInfinite()) HollowCarveBoundaries.BETWEEN_WOOD_AND_CUT else upper
    }

    /**
     * 下一阶工序名；已到打磨阶返回“无”。
     *
     * 用途：工序注记里提示下一步，避免打磨之后再被排一道开音孔。
     */
    fun nextStageLabel(model: HollowCarveStepModel): String {
        if (!model.isResolved) {
            return "未定"
        }
        val nextCode = model.stage.code + 1
        val next = HollowCarveStage.values().firstOrNull { it.code == nextCode }
        return next?.label ?: "无"
    }
}
