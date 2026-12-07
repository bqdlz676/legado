package io.legado.app.core.host.sugarcaneform

/**
 * 蔗料形制核算主持：把入磨前的三项称量换算成可榨汁量、出糖率与蔗渣量。
 *
 * 口径来源：古法制糖三榨法注记，只做工艺术推算，不接现代糖厂设备参数。
 * 适用条件：输入重量为同单位毛重（斤），两个比率均为 0–1 小数；
 * 任何越界入参返回带错误码的模型，不抛异常、不产生除零。
 */
object SugarcaneFormHost {

    /** 三榨取汁系数：头榨、二榨、三榨累计榨出可流汁占非纤维部分的比例。 */
    private const val EXTRACTION_RATIO = 0.85

    /** 澄清除杂留存率：清汁环节滤去泥沫浮杂后留下的汁液比例。 */
    private const val CLARIFY_RETENTION = 0.92

    /** 结晶得率：清汁熬煮结晶后实际成糖占汁中糖分的比例。 */
    private const val CRYSTAL_YIELD = 0.85

    /** 蔗渣残留水分上浮：压榨后纤维渣仍带潮，渣量比干纤维略高。 */
    private const val BAGASSE_MOISTURE = 0.12

    /** 出糖率分级阈值·优：对蔗出糖率达到此线记优。 */
    private const val GRADE_HIGH = 0.09

    /** 出糖率分级阈值·中：高于此线记中，低于记薄。 */
    private const val GRADE_MID = 0.05

    /** 成糖估算浮动：经验上下限按估算值上下浮动一成。 */
    private const val SUGAR_MARGIN = 0.10

    /**
     * 核算一捆蔗料。
     *
     * 校验顺序从通用崩坏到具体越界：先拦非有限数（NaN/Inf 无法比较大小），
     * 再拦重量，再拦两个比率，最后拦物料矛盾；每一步命中即返回错误模型，
     * 保证后续公式只在合法区间内取值。
     */
    fun calculate(
        stalkWeight: Double,
        sugarRatio: Double,
        fiberRatio: Double
    ): SugarcaneFormModel {
        if (!stalkWeight.isFinite() || !sugarRatio.isFinite() || !fiberRatio.isFinite()) {
            return SugarcaneFormModel.invalid(
                SugarcaneFormModel.CODE_NON_FINITE,
                "入参含 NaN 或无穷，无法称量核算"
            )
        }
        if (stalkWeight <= 0.0) {
            return SugarcaneFormModel.invalid(
                SugarcaneFormModel.CODE_WEIGHT_INVALID,
                "蔗茎重必须大于零，当前 $stalkWeight"
            )
        }
        if (sugarRatio < 0.0 || sugarRatio > 1.0) {
            return SugarcaneFormModel.invalid(
                SugarcaneFormModel.CODE_SUGAR_OUT_OF_RANGE,
                "含糖率须在 0–1 之间，当前 $sugarRatio"
            )
        }
        if (fiberRatio < 0.0 || fiberRatio > 1.0) {
            return SugarcaneFormModel.invalid(
                SugarcaneFormModel.CODE_FIBER_OUT_OF_RANGE,
                "纤维率须在 0–1 之间，当前 $fiberRatio"
            )
        }
        if (sugarRatio + fiberRatio > 1.0) {
            return SugarcaneFormModel.invalid(
                SugarcaneFormModel.CODE_MATERIAL_CONFLICT,
                "含糖与纤维之和超过整茎，配方不成立"
            )
        }

        val juiceAvailable = computeJuice(stalkWeight, fiberRatio)
        val sugarYield = computeYield(sugarRatio)
        val bagasse = computeBagasse(stalkWeight, fiberRatio)

        return SugarcaneFormModel(
            stalkWeight = stalkWeight,
            sugarRatio = sugarRatio,
            fiberRatio = fiberRatio,
            juiceAvailable = juiceAvailable,
            sugarYield = sugarYield,
            bagasse = bagasse,
            errorCode = SugarcaneFormModel.CODE_OK,
            errorMsg = ""
        )
    }

    /**
     * 可榨汁量 = 茎重 × (1 − 纤维率) × 取汁系数。
     * 为什么先扣纤维：纤维是榨不出汁的骨络部分，留在料里只增渣不增汁；
     * 非纤维部分再按三榨累计取汁率折算。纤维率合法已由调用方保证，此处不做除零。
     */
    private fun computeJuice(stalkWeight: Double, fiberRatio: Double): Double {
        val nonFiber = stalkWeight * (1.0 - fiberRatio)
        return nonFiber * EXTRACTION_RATIO
    }

    /**
     * 出糖率（对蔗）= 含糖率 × 澄清留存 × 结晶得率。
     * 为什么乘两道留存：从蔗中含糖到终糖，中间先滤清汁、再熬结晶，两道都有损耗；
     * 该率以整茎为分母，便于和批次总茎重直接相乘估算总糖。
     */
    private fun computeYield(sugarRatio: Double): Double {
        return sugarRatio * CLARIFY_RETENTION * CRYSTAL_YIELD
    }

    /**
     * 蔗渣量 = 茎重 × 纤维率 × (1 + 残留水分上浮)。
     * 为什么带水分上浮：刚榨出的渣仍潮，直接按干纤维记会偏低，
     * 按潮渣记才和出渣称量对得上；水分上浮系数为经验注记值。
     */
    private fun computeBagasse(stalkWeight: Double, fiberRatio: Double): Double {
        return stalkWeight * fiberRatio * (1.0 + BAGASSE_MOISTURE)
    }

    /**
     * 估算单捆成糖重量：茎重 × 出糖率。
     * 适用条件：仅对 isValid 的模型调用；不合格料出糖已被 Host 归零，
     * 调用方仍应先判 isValid，避免把错误模型的零值当成真实估算。
     */
    fun estimateSugar(model: SugarcaneFormModel): Double {
        if (!model.isValid) return 0.0
        return model.stalkWeight * model.sugarYield
    }

    /**
     * 清汁量：可榨汁再扣澄清除杂损失。
     * 为什么单列：头榨汁与入熬汁不是一回事，台账要分清汁有多少进锅，
     * 不能拿可榨汁量直接当熬煮投料。
     */
    fun clarifiedJuice(model: SugarcaneFormModel): Double {
        if (!model.isValid) return 0.0
        return model.juiceAvailable * CLARIFY_RETENTION
    }

    /**
     * 干纤维量：茎重 × 纤维率，未带潮渣水分。
     * 用途：和潮渣量对照，判断渣中带水是否偏高；干纤维是榨不出汁的骨络。
     */
    fun dryFiber(model: SugarcaneFormModel): Double {
        if (!model.isValid) return 0.0
        return model.stalkWeight * model.fiberRatio
    }

    /**
     * 出糖率分级：优 / 中 / 薄。
     * 分级理由：糖坊按糖率排榨蔗先后，高糖率先榨、低糖率搭配榨；
     * 阈值为古法经验注记，不合格料一律归薄，不进入优中档位。
     */
    fun yieldGrade(model: SugarcaneFormModel): String {
        if (!model.isValid) return "薄"
        return when {
            model.sugarYield >= GRADE_HIGH -> "优"
            model.sugarYield >= GRADE_MID -> "中"
            else -> "薄"
        }
    }

    /**
     * 汁中含糖折算：出糖量 / 可榨汁量，看每斤汁能出多少糖。
     * 适用条件：可榨汁量为零时返回零，避免除零；该比值低于整茎出糖率，
     * 因为分母换成了汁而不是整茎。
     */
    fun sugarPerJuice(model: SugarcaneFormModel): Double {
        if (!model.isValid || model.juiceAvailable <= 0.0) return 0.0
        return estimateSugar(model) / model.juiceAvailable
    }

    /** 渣汁比：潮渣与可榨汁之比，偏高说明纤维重、料偏干。 */
    fun bagasseJuiceRatio(model: SugarcaneFormModel): Double {
        if (!model.isValid || model.juiceAvailable <= 0.0) return 0.0
        return model.bagasse / model.juiceAvailable
    }

    /**
     * 是否偏干料：纤维率超过三成记为偏干。
     * 理由：偏干料出汁薄，榨时要配多汁料搭榨；阈值取三成为经验注记，
     * 不合格料不参与干湿判定，一律按否处理。
     */
    fun isDryMaterial(model: SugarcaneFormModel): Boolean {
        if (!model.isValid) return false
        return model.fiberRatio > 0.30
    }

    /** 单斤茎重可榨汁：可榨汁量 / 茎重，便于跨捆比较料的多汁程度。 */
    fun juicePerStalkJin(model: SugarcaneFormModel): Double {
        if (!model.isValid || model.stalkWeight <= 0.0) return 0.0
        return model.juiceAvailable / model.stalkWeight
    }

    /**
     * 成糖估算区间：点估计上下浮动一成。
     * 为什么给区间不给单点：古法熬煮结晶受火候影响，单点估算偏死，
     * 区间便于台账留余量；不合格料区间两端归零。
     */
    fun estimateSugarRange(model: SugarcaneFormModel): Pair<Double, Double> {
        if (!model.isValid) return 0.0 to 0.0
        val point = estimateSugar(model)
        val low = point * (1.0 - SUGAR_MARGIN)
        val high = point * (1.0 + SUGAR_MARGIN)
        return low to high
    }

    /**
     * 形制短注：供工序台账抄写。
     * 为什么保留文字注记：古法糖坊以笔记账，比率与渣量都要落成可读句子，
     * 数字与文字一起返回，下游不必再拼口径。
     */
    fun describe(model: SugarcaneFormModel): String {
        if (!model.isValid) return "形制不合格：${model.errorMsg}"
        return "茎重 ${model.stalkWeight} 斤，可榨汁 ${round2(model.juiceAvailable)} 斤，" +
            "出糖率 ${round2(model.sugarYield)}，蔗渣 ${round2(model.bagasse)} 斤"
    }

    /** 保留两位小数：台账抄写用，避免长浮点串入注记。 */
    private fun round2(value: Double): Double {
        return Math.round(value * 100.0) / 100.0
    }
}
