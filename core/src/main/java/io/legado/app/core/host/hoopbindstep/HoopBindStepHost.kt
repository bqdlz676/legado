package io.legado.app.core.host.hoopbindstep

/**
 * 箍桶分阶裁决器：按当前箍位在桶高上的占比，判定落在哪一道工序阶。
 * 设计约束：非法入参落错误码并返回确定对象，不抛异常；除法先护分母；
 * 边界值归属写死为“归高阶”，理由见 classify 内注释。
 */
class HoopBindStepHost {

    /**
     * 落阶主入口。
     * 判定顺序：先护总高有限性与正定性 → 再护箍位有限性与区间 → 最后按比例落阶。
     * 为什么先护总高：比例 = 箍位/总高，总高一旦非法，后续比较全部失去基准。
     */
    fun classify(input: HoopStageInput): HoopStageResult {
        val total = input.totalHeightCm
        val position = input.heightCm

        if (!isFinite(total)) {
            return fail(HoopStageCode.ERR_HEIGHT_NOT_FINITE, "桶高非有限值，无法分阶")
        }
        if (!isFinite(position)) {
            return fail(HoopStageCode.ERR_POSITION_NOT_FINITE, "箍位高度非有限值，无法分阶")
        }
        if (total <= 0.0) {
            return fail(HoopStageCode.ERR_TOTAL_HEIGHT_NON_POSITIVE, "桶高非正，比例无意义")
        }
        if (position < 0.0) {
            return fail(HoopStageCode.ERR_POSITION_NEGATIVE, "箍位在桶底以下，不存在")
        }
        if (position > total) {
            return fail(HoopStageCode.ERR_POSITION_OVER_TOP, "箍位高出桶身，超出总高")
        }

        val ratio = position / total
        val stage = classifyByRatio(ratio)
        val bandIndex = nearestBandIndex(ratio)

        return HoopStageResult(
            stage = stage,
            ratio = ratio,
            bandIndex = bandIndex,
            errorCode = HoopStageCode.OK,
            message = "落阶：${stage.label}",
        )
    }

    /**
     * 按高度占比落阶。
     * 边界归属写死：恰好在 B1/B2/B3/B4 上的值一律归高阶（含边界即跨入下一阶）。
     * 理由：箍位刻度到达分界，说明上一道工序的位置已经就位，就高判定可避免同一高度
     * 被相邻两阶重复统计；若归低阶，收口段 B4 附近的箍会被误留在上箍阶。
     */
    private fun classifyByRatio(ratio: Double): HoopStage {
        return when {
            ratio < HoopStageBoundaries.B1 -> HoopStage.SELECT_BOARD
            ratio < HoopStageBoundaries.B2 -> HoopStage.PLANE_ARC
            ratio < HoopStageBoundaries.B3 -> HoopStage.JOIN_BODY
            ratio < HoopStageBoundaries.B4 -> HoopStage.PUT_HOOP
            else -> HoopStage.TEST_LEAK
        }
    }

    /**
     * 计算四档箍位距桶底的实际高度（厘米）。
     * 总高非法时返回空表而不是 null：调用方遍历空表即知无箍位可落，不必再判空。
     */
    fun bandHeights(totalHeightCm: Double): List<Double> {
        if (!isFinite(totalHeightCm) || totalHeightCm <= 0.0) {
            return emptyList()
        }
        return HoopStageBoundaries.BAND_FRACTIONS.map { fraction ->
            fraction * totalHeightCm
        }
    }

    /**
     * 取当前比例下方最近一档箍位序号；一道箍都没到返回 -1。
     * 为什么用“下方最近”：箍位是自底向上逐道压上的，序号反映已压到第几道。
     */
    private fun nearestBandIndex(ratio: Double): Int {
        var index = -1
        for (i in HoopStageBoundaries.BAND_FRACTIONS.indices) {
            if (ratio >= HoopStageBoundaries.BAND_FRACTIONS[i]) {
                index = i
            }
        }
        return index
    }

    /**
     * 预检位置是否合法：供调用方在落阶前快速判断，不返回错误码对象。
     * 合法条件与 classify 完全一致：总高为正、箍位有限且落在桶身区间内。
     */
    fun isValidPosition(input: HoopStageInput): Boolean {
        if (!isFinite(input.totalHeightCm) || input.totalHeightCm <= 0.0) {
            return false
        }
        if (!isFinite(input.heightCm)) {
            return false
        }
        return input.heightCm >= 0.0 && input.heightCm <= input.totalHeightCm
    }

    /** 箍道序号转文案：-1 记未压箍，0..3 对应自底向上各道，越界回退未知。 */
    fun bandLabel(bandIndex: Int): String {
        return when (bandIndex) {
            -1 -> "未压箍"
            0 -> "底箍"
            1 -> "腰下箍"
            2 -> "腰上箍"
            3 -> "口箍"
            else -> "未知箍位"
        }
    }

    /** 有限性判定：NaN 与无穷均视为非法。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    /** 统一构造失败对象：stage 回退首阶，比例与序号回退安全默认，绝不返回 null。 */
    private fun fail(code: Int, message: String): HoopStageResult {
        return HoopStageResult(
            stage = HoopStage.SELECT_BOARD,
            ratio = 0.0,
            bandIndex = -1,
            errorCode = code,
            message = message,
        )
    }
}
