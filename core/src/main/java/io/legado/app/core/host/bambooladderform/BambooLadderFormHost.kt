package io.legado.app.core.host.bambooladderform

import kotlin.math.floor
import kotlin.math.abs

/**
 * 梯身形制宿主（BambooLadderFormHost）。
 *
 * 职责：只做入参校验与工艺推导，输出 FormState；不读时钟、不持随机、不碰平台 API。
 * 同一组入参反复调用得到相等状态（幂等），宿主内部不存可变演算现场。
 */
class BambooLadderFormHost {

    /**
     * 主入口：由梯长、梃径、步距推导梯身规格。
     *
     * @param riseMm 梯长（竖直登高投影，毫米）
     * @param stileDiameterMm 边梃直径（毫米）
     * @param stepSpacingMm 步距（毫米）
     * @param nowMs 调用时刻（毫秒）；本包不读系统钟，时刻仅由调用方带入留痕
     * @return FormState：成形或失败，绝不抛异常
     */
    fun evaluate(
        riseMm: Double,
        stileDiameterMm: Double,
        stepSpacingMm: Double,
        nowMs: Long,
    ): FormState {
        // 先查 NaN：NaN 参与比较恒为 false，若放在正负判断之后会被误当越界值放过。
        val nanCode = detectNan(riseMm, stileDiameterMm, stepSpacingMm)
        if (nanCode != FormErrorCode.OK) {
            return FormState.Failed(nanCode, "参数含非数（NaN），拒绝成形")
        }

        // 校验顺序先于计算：任何脏数先转错误态，避免拿它参与除法或下料。
        val positiveCode = detectNotPositive(riseMm, stileDiameterMm, stepSpacingMm)
        if (positiveCode != FormErrorCode.OK) {
            return FormState.Failed(positiveCode, explainPositive(positiveCode))
        }

        val rangeCode = detectOutOfRange(riseMm, stileDiameterMm, stepSpacingMm)
        if (rangeCode != FormErrorCode.OK) {
            return FormState.Failed(rangeCode, explainRange(rangeCode))
        }

        // 到这里三项参数均为正值且落在工艺区间，可安全下料计算。
        val rungCount = countRungs(riseMm, stepSpacingMm)
        val crossbarCount = countCrossbars(rungCount)
        val faceSlopeMm = computeFaceSlope(rungCount, stepSpacingMm, stileDiameterMm)
        val rungStockLengthMm = computeRungStock(rungCount, stileDiameterMm)
        val lashingPoints = countLashingPoints(rungCount)
        val stileStockLengthMm = computeStileStock(faceSlopeMm)
        val estimatedWeightKg = estimateWeight(stileStockLengthMm, rungStockLengthMm)
        val comfortNote = spacingVerdict(stepSpacingMm)
        val riseNote = riseVerdict(riseMm)

        val spec = FormSpec(
            riseMm = riseMm,
            stileDiameterMm = stileDiameterMm,
            stepSpacingMm = stepSpacingMm,
            rungCount = rungCount,
            crossbarCount = crossbarCount,
            faceSlopeMm = faceSlopeMm,
            rungStockLengthMm = rungStockLengthMm,
            lashingPoints = lashingPoints,
            stileStockLengthMm = stileStockLengthMm,
            estimatedWeightKg = estimatedWeightKg,
            errorCode = FormErrorCode.OK,
            note = describeForm(riseMm, rungCount, faceSlopeMm, comfortNote, riseNote, nowMs),
        )
        return FormState.Computed(spec)
    }

    /** 查 NaN：任一项为非数即返回对应错误码，全过返回 OK。 */
    private fun detectNan(riseMm: Double, diamMm: Double, spacingMm: Double): Int {
        if (riseMm.isNaN() || diamMm.isNaN() || spacingMm.isNaN()) {
            return FormErrorCode.HAS_NAN
        }
        return FormErrorCode.OK
    }

    /** 查非正：先梯长、再梃径、最后步距；步距为零同时是除零根源，单列一码。 */
    private fun detectNotPositive(riseMm: Double, diamMm: Double, spacingMm: Double): Int {
        if (riseMm <= 0.0) {
            return FormErrorCode.RISE_NOT_POSITIVE
        }
        if (diamMm <= 0.0) {
            return FormErrorCode.DIAM_NOT_POSITIVE
        }
        if (spacingMm <= 0.0) {
            return FormErrorCode.SPACING_NOT_POSITIVE
        }
        return FormErrorCode.OK
    }

    /** 查区间：三项分别对照工艺上下限，越界即归各自错误码。 */
    private fun detectOutOfRange(riseMm: Double, diamMm: Double, spacingMm: Double): Int {
        if (riseMm < FormCraft.RISE_MIN_MM || riseMm > FormCraft.RISE_MAX_MM) {
            return FormErrorCode.RISE_OUT_OF_RANGE
        }
        if (diamMm < FormCraft.DIAM_MIN_MM || diamMm > FormCraft.DIAM_MAX_MM) {
            return FormErrorCode.DIAM_OUT_OF_RANGE
        }
        if (spacingMm < FormCraft.SPACING_MIN_MM || spacingMm > FormCraft.SPACING_MAX_MM) {
            return FormErrorCode.SPACING_OUT_OF_RANGE
        }
        return FormErrorCode.OK
    }

    /** 非正错误码的可读说明，按码取句，避免把判断串散落在调用处。 */
    private fun explainPositive(code: Int): String = when (code) {
        FormErrorCode.RISE_NOT_POSITIVE -> "梯长必须为正，零或负值不成形"
        FormErrorCode.DIAM_NOT_POSITIVE -> "边梃径必须为正，零径无梃可立"
        FormErrorCode.SPACING_NOT_POSITIVE -> "步距必须为正，零步距兼作除零防护"
        else -> "参数非正"
    }

    /** 越界错误码的可读说明，指明对照的工艺区间。 */
    private fun explainRange(code: Int): String = when (code) {
        FormErrorCode.RISE_OUT_OF_RANGE ->
            "梯长应在 ${FormCraft.RISE_MIN_MM}–${FormCraft.RISE_MAX_MM} 毫米之间"
        FormErrorCode.DIAM_OUT_OF_RANGE ->
            "边梃径应在 ${FormCraft.DIAM_MIN_MM}–${FormCraft.DIAM_MAX_MM} 毫米之间"
        FormErrorCode.SPACING_OUT_OF_RANGE ->
            "步距应在 ${FormCraft.SPACING_MIN_MM}–${FormCraft.SPACING_MAX_MM} 毫米之间"
        else -> "参数越界"
    }

    /**
     * 踏步数：首踏贴地、末踏登顶，竖直方向被步距切成 floor(L/s) 段，
     * 踏棍数 = 段数 + 1（两端各一根）。入参已保证步距为正，不会除零。
     */
    private fun countRungs(riseMm: Double, spacingMm: Double): Int {
        val segments = floor(riseMm / spacingMm).toInt()
        return segments + 1
    }

    /** 横档需量：每踏一档踏棍，另加首末两端绑扎端档收束梃身。 */
    private fun countCrossbars(rungCount: Int): Int {
        return rungCount + FormCraft.END_CROSSBARS
    }

    /**
     * 梯面斜长：首末踏棍中心沿梃身相距 (n-1)·s，
     * 两端各留一个梃径的出头供绑扎收头，故再加 2·d。
     */
    private fun computeFaceSlope(rungCount: Int, spacingMm: Double, diamMm: Double): Double {
        val centerSpan = (rungCount - 1).toDouble() * spacingMm
        val endAllowance = 2.0 * diamMm
        return centerSpan + endAllowance
    }

    /**
     * 踏棍用料总长：单棍长 = 跨梃内距 + 两端出头 + 包裹梃径的余量 2·d，
     * 再乘踏棍根数；用于备料时估算竹棍吨位。
     */
    private fun computeRungStock(rungCount: Int, diamMm: Double): Double {
        val perRung = FormCraft.RUNG_SPAN_MM + 2.0 * FormCraft.RUNG_HEAD_MM + 2.0 * diamMm
        return rungCount.toDouble() * perRung
    }

    /** 绑扎点总数：每根踏棍在左右梃交接处各扎一点。 */
    private fun countLashingPoints(rungCount: Int): Int {
        return rungCount * FormCraft.LASH_POINTS_PER_RUNG
    }

    /**
     * 梃身备料总长：两根主梃，每根斜长加端头加长，便于截头与绑扎收头。
     */
    private fun computeStileStock(faceSlopeMm: Double): Double {
        val perStile = faceSlopeMm + FormCraft.STILE_END_ALLOWANCE_MM
        return 2.0 * perStile
    }

    /**
     * 估算整梯用料重量：梃身与踏棍总长乘经验密度系数。
     * 用途：排产备料估算，不作称重结算；系数取常规老竹折算值。
     */
    private fun estimateWeight(stileStockMm: Double, rungStockMm: Double): Double {
        val totalStockMm = stileStockMm + rungStockMm
        return totalStockMm * FormCraft.BAMBOO_WEIGHT_PER_MM
    }

    /**
     * 步距舒适度判定：贴近中线记舒适；偏向下限记偏密，偏向上限记偏疏。
     * 理由：步距直接决定抬腿幅度，备料时要把偏密偏疏写进注记，便于排产调整。
     */
    private fun spacingVerdict(spacingMm: Double): String {
        val diff = abs(spacingMm - FormCraft.SPACING_COMFORT_MM)
        return when {
            diff <= FormCraft.SPACING_TOLERANCE_MM -> "步距舒适"
            spacingMm < FormCraft.SPACING_COMFORT_MM -> "步距偏密，踏感零碎"
            else -> "步距偏疏，抬腿吃力"
        }
    }

    /** 梯长余量判定：接近上限标注挠度风险，便于安排加固端档。 */
    private fun riseVerdict(riseMm: Double): String {
        val ratio = riseMm / FormCraft.RISE_MAX_MM
        return when {
            ratio >= 0.9 -> "梯长接近上限，注意中段挠度"
            ratio <= 0.2 -> "梯长偏短，作矮梯使用"
            else -> "梯长处于常规区间"
        }
    }

    /** 成形注记：把关键量级与舒适度写进一句工艺说明，便于台账回溯。 */
    private fun describeForm(
        riseMm: Double,
        rungCount: Int,
        slopeMm: Double,
        comfortNote: String,
        riseNote: String,
        nowMs: Long,
    ): String {
        return "梯长 $riseMm 毫米，踏步 $rungCount 根，斜长约 $slopeMm 毫米；$comfortNote；$riseNote；留痕时刻 $nowMs"
    }
}
