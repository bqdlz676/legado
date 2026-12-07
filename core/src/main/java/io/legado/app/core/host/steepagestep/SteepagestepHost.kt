package io.legado.app.core.host.steepagestep

/**
 * 出汤落阶主机：按边界表把温度归入五阶，等值归属左闭右开、归高阶；附阶序推进与边界温差。
 *
 * 判定口径：
 * 1. 先探 NaN，再探物理界，最后查表落阶；顺序写死保证同一坏输入永远落同一错误码。
 * 2. 非法温度返回 valid=false 的确定结果，不抛异常；查表只在合法分支执行。
 * 3. 边界表为 companion 常量，改温只改表，判定逻辑不动。
 */
class SteepagestepHost {

    /** 最近一次落阶结论；外部只读，重算整体替换。 */
    var state: StageResult = StageResult.initial()
        private set

    /** 入口：判定水温落阶，写入 state 并返回。同温度重复判定结果一致（幂等）。 */
    fun classify(tempC: Double): StageResult {
        val reason = validate(tempC)
        val result = if (reason == StageReason.OK) {
            val boundary = locate(tempC)
            StageResult(
                reason = StageReason.OK,
                stage = boundary.stage,
                boundary = boundary,
                tempC = tempC,
                ordinal = StageBounds.ordinalOf(boundary.stage),
                valid = true,
                note = "落${boundary.label}",
            )
        } else {
            StageResult(
                reason = reason,
                stage = SteepStage.CHU_FEI,
                boundary = null,
                tempC = tempC,
                ordinal = 0,
                valid = false,
                note = describe(reason),
            )
        }
        state = result
        return result
    }

    /** 批量落阶：逐条独立判定，单条非法不拖垮整批；返回顺序与入参一致。 */
    fun classifyBatch(temps: List<Double>): List<StageResult> = temps.map { classify(it) }

    /** 校验：NaN 最前（NaN 比较恒 false，先比大小会漏判），再查物理界。 */
    private fun validate(tempC: Double): StageReason {
        if (tempC.isNaN()) return StageReason.TEMP_NAN
        if (tempC < StageBounds.TEMP_MIN || tempC > StageBounds.TEMP_MAX) return StageReason.TEMP_OUT_OF_RANGE
        return StageReason.OK
    }

    /**
     * 查表落阶：命中 low ≤ t < high。表内区间首尾相接且左闭右开，边界值自然归高阶。
     * 理论上合法温度必命中一行；兜底返回初沸边界，避免返回 null。
     */
    private fun locate(tempC: Double): StageBoundary =
        BOUNDARIES.firstOrNull { tempC >= it.lowInclusive && tempC < it.highExclusive }
            ?: BOUNDARIES.first()

    /** 下一阶：已是腾波（最高阶）返回 null，由调用方判断是否还能推进。 */
    fun nextStage(stage: SteepStage): SteepStage? {
        val ordinal = StageBounds.ordinalOf(stage)
        return BOUNDARIES.getOrNull(ordinal + 1)?.stage
    }

    /** 当前温度距本阶上边界还差多少 ℃；最高阶无上边界，返回正无穷表示仍可升温。 */
    fun gapToNextBoundary(result: StageResult): Double {
        val boundary = result.boundary ?: return Double.NaN
        if (boundary.highExclusive.isInfinite()) return Double.POSITIVE_INFINITY
        return boundary.highExclusive - result.tempC
    }

    /** 取某阶的候汤动作；动作与边界表同源，避免提示文案与落阶口径两张皮。 */
    fun actionOf(stage: SteepStage): StageAction =
        BOUNDARIES.firstOrNull { it.stage == stage }?.action ?: StageAction.WAIT

    /** 取某阶整卡提示：阶名/动作/提示语一次取出，前端不必再拼边界表字段。 */
    fun cueOf(stage: SteepStage): StageCue {
        val b = BOUNDARIES.firstOrNull { it.stage == stage } ?: BOUNDARIES.first()
        return StageCue(b.stage, b.label, b.action, b.cue)
    }

    /** 某阶建议温度区间：返回下界（含）与上界（不含）；首末阶用 ±Infinity 表达开口。 */
    fun suggestRange(stage: SteepStage): Pair<Double, Double> {
        val b = BOUNDARIES.firstOrNull { it.stage == stage } ?: BOUNDARIES.first()
        return b.lowInclusive to b.highExclusive
    }

    /** 是否已到腾波滚浪阶：到顶阶才可出汤浸茶，未到顶阶前端不应放行 steep 动作。 */
    fun isBoiling(result: StageResult): Boolean = result.stage == SteepStage.TENG_BO

    /** 阶名直取：非法结果返回空串，合法结果返回边界表 label。 */
    fun labelOf(result: StageResult): String = result.boundary?.label ?: ""

    /** 阶中温：上下界算术中点；开口阶（无穷界）退化为靠近有限一端的参考值，不返 NaN。 */
    fun midpointOf(result: StageResult): Double {
        val b = result.boundary ?: return 0.0
        return when {
            b.lowInclusive.isInfinite() -> b.highExclusive - 10.0
            b.highExclusive.isInfinite() -> b.lowInclusive + 10.0
            else -> (b.lowInclusive + b.highExclusive) / 2.0
        }
    }

    /** 阶区间人读描述：合法结果给“下界–上界 ℃”，非法给空串。 */
    fun describeRange(result: StageResult): String {
        val b = result.boundary ?: return ""
        val low = if (b.lowInclusive.isInfinite()) "0" else b.lowInclusive.toString()
        val high = if (b.highExclusive.isInfinite()) "110" else b.highExclusive.toString()
        return "$low–$high ℃"
    }

    /** 打包落阶报告：结果 + 提示卡 + 阶中温，一次返回给展示层。 */
    fun reportOf(result: StageResult): StageReport {
        val cue = cueOf(result.stage)
        return StageReport(result, cue, midpointOf(result))
    }

    /** 边界表阶数：恒为 5，供测试与前端校验表是否被改残。 */
    fun stageCount(): Int = BOUNDARIES.size

    /** 阶序比较：a 早于 b 返回 true；同阶返回 false。 */
    fun isBefore(a: SteepStage, b: SteepStage): Boolean =
        StageBounds.ordinalOf(a) < StageBounds.ordinalOf(b)

    /** 错误码到人读说明。 */
    private fun describe(reason: StageReason): String = when (reason) {
        StageReason.OK -> "落阶成功"
        StageReason.TEMP_NAN -> "水温不是数字"
        StageReason.TEMP_INVALID -> "水温非法"
        StageReason.TEMP_OUT_OF_RANGE -> "水温超出常压物理界"
    }

    companion object {
        /**
         * 五阶边界表：温度口径参考传统候汤说，蟹眼约 75℃ 起、鱼眼约 85℃ 起、
         * 涌泉约 92℃ 起、腾波约 98℃ 起；初沸为 75℃ 以下。
         * 无穷界用 ±Infinity 表达，避免在首末阶写死可疑的硬编码端点。
         * 动作与提示随阶走：初沸只候汤，蟹眼观察，鱼眼/涌泉可注汤，腾波需稍凉。
         */
        val BOUNDARIES: List<StageBoundary> = listOf(
            StageBoundary(SteepStage.CHU_FEI, Double.NEGATIVE_INFINITY, 75.0, "初沸", StageAction.WAIT, "锅底微响，继续候汤"),
            StageBoundary(SteepStage.XIE_YAN, 75.0, 85.0, "蟹眼", StageAction.CHECK, "蟹眼小泡，观察气泡密度"),
            StageBoundary(SteepStage.YU_YAN, 85.0, 92.0, "鱼眼", StageAction.POUR, "鱼眼气泡，可温杯注水"),
            StageBoundary(SteepStage.YONG_QUAN, 92.0, 98.0, "涌泉", StageAction.POUR, "涌泉连珠，宜冲泡紧压茶"),
            StageBoundary(SteepStage.TENG_BO, 98.0, Double.POSITIVE_INFINITY, "腾波", StageAction.STEEP, "腾波滚浪，稍凉再注以免烫熟"),
        )
    }
}
