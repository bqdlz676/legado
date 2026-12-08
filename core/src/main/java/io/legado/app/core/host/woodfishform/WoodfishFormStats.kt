package io.legado.app.core.host.woodfishform

/**
 * 鱼身形制汇总注记（woodfishform Stats）。
 *
 * Stats 层只把 Host 算出的几何量转成工艺判语与密度指标，不回改入参，
 * 也不做跨包汇总；判语边界值归属在注释里写死，避免后续调参时口径漂移。
 */

/**
 * 形制判语结果。
 *
 * @param volumePerLength 单位鱼长内腔体积（立方毫米/毫米），衡量腔室相对鱼身的饱满度
 * @param wallGrade 壁厚判语：厚壁 / 适中 / 薄壁
 * @param resonanceClass 共鸣判语：饱满 / 适中 / 浅腔
 * @param riskNote 风险提示，形制越界或薄壁掏穿风险时给出文字说明
 */
data class WoodfishFormStatsSnapshot(
    val volumePerLength: Double,
    val wallGrade: String,
    val resonanceClass: String,
    val shapeLabel: String,
    val riskNote: String
)

/** 外形长径比判语阈值。 */
object WoodfishShapeGrade {
    /** 长径比 ≥ 该值判修长。 */
    const val SLENDER = 2.2

    /** 长径比 ≥ 该值且低于修长线判适中。 */
    const val MID = 1.5

    /** 低于该值判粗短。 */
    const val STOUT = 1.5
}

/** 壁厚判语阈值（占腹径比）。边界值归属在 [classifyWall] 中写死。 */
object WoodfishWallGrade {
    /** 比值 ≥ 该值判厚壁；木胎厚实，共鸣传导稳但偏重。 */
    const val THICK = 0.35

    /** 比值 ≥ 该值且低于厚壁线判适中；介于厚薄之间，工艺余量最常见。 */
    const val MEDIUM = 0.20

    /** 低于该值判薄壁；发音脆但有掏穿风险。 */
    const val THIN = 0.20
}

/** 共鸣判语阈值（充盈比）。 */
object WoodfishResonanceClass {
    /** 充盈比 ≥ 该值判饱满；腔室张开充分。 */
    const val FULL = 0.60

    /** 充盈比 ≥ 该值且低于饱满线判适中。 */
    const val MID = 0.30

    /** 低于该值判浅腔；腔扁共鸣弱。 */
    const val SHALLOW = 0.30
}

/** 形制汇总入口。 */
class WoodfishFormStats {

    /**
     * 单位鱼长腔体积。
     *
     * 为什么除以鱼长：同体积下鱼越长腔越分散，按鱼长归一后才能比较不同规格的腔室饱满度。
     * 鱼长非正返回 0，防除零；非法形制的入参本就已被 Host 拦掉，这里再兜一层。
     */
    fun volumePerLength(result: WoodfishFormResult): Double {
        val length = result.model.length
        if (length <= 0.0) {
            return 0.0
        }
        return result.cavityVolume / length
    }

    /**
     * 壁厚判语。
     *
     * 边界归属写死：比值恰等于 0.35 归“适中”而不是厚壁，恰等于 0.20 归“薄壁”而不是适中。
     * 理由：边界厚度处工艺余量临界，判厚一档会掩盖薄壁风险，故边界向薄侧归并，
     * 让复核人按更紧的一档看待；这与掏膛分阶包“边界归厚侧”的取向相反，
     * 因为那里防的是跳步，这里防的是漏检风险。
     */
    fun classifyWall(uniformity: Double): String {
        return when {
            uniformity >= WoodfishWallGrade.THICK -> "厚壁"
            uniformity >= WoodfishWallGrade.MEDIUM -> "适中"
            else -> "薄壁"
        }
    }

    /**
     * 外形判语。
     *
     * 边界归属写死：长径比恰等于 2.2 归“适中”而不是修长，恰等于 1.5 归“粗短”而不是适中。
     * 理由与壁厚判语一致：临界值按偏紧一档记注，避免把粗短坯高估成修长。
     * 腹径非正时返回“外形未定”，不抛异常。
     */
    fun classifyShape(length: Double, bellyDiameter: Double): String {
        if (bellyDiameter <= 0.0) {
            return "外形未定"
        }
        val ratio = length / bellyDiameter
        return when {
            ratio >= WoodfishShapeGrade.SLENDER -> "修长"
            ratio >= WoodfishShapeGrade.MID -> "适中"
            else -> "粗短"
        }
    }

    /**
     * 共鸣判语。
     *
     * 边界归属写死：充盈比恰等于 0.60 归“适中”而不是饱满，恰等于 0.30 归“浅腔”而不是适中。
     * 理由同壁厚：临界值按偏弱一档记注，避免注记把浅腔高估成饱满。
     */
    fun classifyResonance(ratio: Double): String {
        return when {
            ratio >= WoodfishResonanceClass.FULL -> "饱满"
            ratio >= WoodfishResonanceClass.MID -> "适中"
            else -> "浅腔"
        }
    }

    /**
     * 生成风险提示。
     *
     * 规则：形制非法直接报越界；壁厚判为薄壁时追加掏穿风险；浅腔追加共鸣不足提示。
     * 多条提示用顿号串联，保证返回的是确定字符串而不是 null。
     */
    fun riskNote(
        result: WoodfishFormResult,
        wallGrade: String,
        resonanceClass: String,
        shapeLabel: String
    ): String {
        if (!result.model.isValid) {
            return "形制越界，未纳入成品注记"
        }
        val notes = mutableListOf<String>()
        if (wallGrade == "薄壁") {
            notes.add("腹壁偏薄，掏膛须防掏穿")
        }
        if (resonanceClass == "浅腔") {
            notes.add("膛浅腔扁，共鸣可能不足")
        }
        if (shapeLabel == "粗短") {
            notes.add("鱼身粗短，腔体易偏闷")
        }
        if (notes.isEmpty()) {
            return "形制余量正常"
        }
        return notes.joinToString("、")
    }

    /**
     * 一次性产出完整判语注记。
     *
     * 调用顺序：先算密度，再定判语，最后拼风险；任一环节输入非法时各判语仍给确定值，
     * 不向调用方抛异常。
     */
    fun summarize(result: WoodfishFormResult): WoodfishFormStatsSnapshot {
        val density = volumePerLength(result)
        val wall = classifyWall(result.wallUniformity)
        val resonance = classifyResonance(result.resonanceRatio)
        val shape = classifyShape(result.model.length, result.model.bellyDiameter)
        val note = riskNote(result, wall, resonance, shape)
        return WoodfishFormStatsSnapshot(
            volumePerLength = density,
            wallGrade = wall,
            resonanceClass = resonance,
            shapeLabel = shape,
            riskNote = note
        )
    }
}
