package io.legado.app.core.host.molasscaskblank

/**
 * 兜底主持：把六类坏输入各自归成确定对象，钳位或取默认值，永不返回 null、不抛异常。
 *
 * 分类顺序从最崩坏到最轻微：先拦 NaN（无法比较、无法钳位），再拦无穷大，
 * 然后负秤、空料、零糖，最后才是超上限与低于下限；
 * 顺序不能反，否则空料会先被零糖或负值分支接走，归类对不上台账。
 * 适用条件：重量与含糖率为任意 double，含 NaN、Inf、负值、越界值。
 */
object MolasscaskBlankHost {

    /**
     * 兜底入口：返回归一后的确定模型。
     * 每一类都写明处置理由：能钳位救回的标 recovered，救不回的取中性默认并留注记。
     */
    fun safeguard(weight: Double, sugarRatio: Double): MolasscaskBlankModel {
        if (weight.isNaN() || sugarRatio.isNaN()) {
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_ALL_NAN,
                caseName = "参数全 NaN",
                weight = MolasscaskBlankModel.DEFAULT_WEIGHT,
                sugarRatio = MolasscaskBlankModel.DEFAULT_SUGAR,
                status = "数值崩坏，取中性默认值，待重新称量",
                recovered = false,
                errorCode = MolasscaskBlankModel.CODE_BROKEN
            )
        }

        if (weight.isInfinite() || sugarRatio.isInfinite()) {
            val clampedWeight = clampWeight(weight)
            val clampedSugar = clampSugar(sugarRatio)
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_OVERSIZE,
                caseName = "极巨超上限",
                weight = clampedWeight,
                sugarRatio = clampedSugar,
                status = "数值无穷，按单捆上限钳位救回，复核记秤",
                recovered = true,
                errorCode = MolasscaskBlankModel.CODE_SAFEGUARDED
            )
        }

        if (weight < 0.0) {
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_NEGATIVE,
                caseName = "负重量",
                weight = 0.0,
                sugarRatio = clampSugar(sugarRatio),
                status = "负秤按称量笔误钳零救回，需补称毛重",
                recovered = true,
                errorCode = MolasscaskBlankModel.CODE_SAFEGUARDED
            )
        }

        if (weight == 0.0) {
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_EMPTY,
                caseName = "空蔗料",
                weight = 0.0,
                sugarRatio = 0.0,
                status = "无料可磨，挂起待补料",
                recovered = false,
                errorCode = MolasscaskBlankModel.CODE_SAFEGUARDED
            )
        }

        if (sugarRatio == 0.0) {
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_ZERO_SUGAR,
                caseName = "零含糖率",
                weight = weight,
                sugarRatio = 0.0,
                status = "有料无糖分，单列不计入出糖批次",
                recovered = false,
                errorCode = MolasscaskBlankModel.CODE_SAFEGUARDED
            )
        }

        if (weight > MolasscaskBlankModel.UPPER_WEIGHT) {
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_OVERSIZE,
                caseName = "极巨超上限",
                weight = MolasscaskBlankModel.UPPER_WEIGHT,
                sugarRatio = clampSugar(sugarRatio),
                status = "超单捆上限，钳到上限救回，疑为多捆串档",
                recovered = true,
                errorCode = MolasscaskBlankModel.CODE_SAFEGUARDED
            )
        }

        if (weight < MolasscaskBlankModel.LOWER_WEIGHT) {
            return MolasscaskBlankModel(
                caseCode = MolasscaskBlankModel.CASE_TINY,
                caseName = "极微低于下限",
                weight = MolasscaskBlankModel.LOWER_WEIGHT,
                sugarRatio = clampSugar(sugarRatio),
                status = "低于称量下限，钳到下限按样品料登记",
                recovered = true,
                errorCode = MolasscaskBlankModel.CODE_SAFEGUARDED
            )
        }

        val safeSugar = clampSugar(sugarRatio)
        val ratioGuarded = safeSugar != sugarRatio
        return MolasscaskBlankModel(
            caseCode = MolasscaskBlankModel.CASE_NORMAL,
            caseName = "合法料",
            weight = weight,
            sugarRatio = safeSugar,
            status = if (ratioGuarded) "比率越界已钳位" else "称量与比率均在区间内",
            recovered = ratioGuarded,
            errorCode = if (ratioGuarded) MolasscaskBlankModel.CODE_SAFEGUARDED else MolasscaskBlankModel.CODE_OK
        )
    }

    /** 重量钳位：无穷或超上限落上限，负值与极微由分类分支先接，此处只收口。 */
    private fun clampWeight(weight: Double): Double {
        if (!weight.isFinite()) return MolasscaskBlankModel.UPPER_WEIGHT
        return if (weight > MolasscaskBlankModel.UPPER_WEIGHT) {
            MolasscaskBlankModel.UPPER_WEIGHT
        } else {
            weight
        }
    }

    /** 含糖率钳到 0–1：比率越界不拦工序，先收口再在注记里标明。 */
    private fun clampSugar(sugarRatio: Double): Double {
        if (sugarRatio < 0.0) return 0.0
        if (sugarRatio > 1.0) return 1.0
        return sugarRatio
    }

    /**
     * 某类兜底是否可救回。
     * 为什么单独问：排产时只把救回料并入批次，未救回料挂起待补，
     * 调用方按此标记分流，不必重复解析注记文字。
     */
    fun isRecoverable(caseCode: Int): Boolean = when (caseCode) {
        MolasscaskBlankModel.CASE_NEGATIVE,
        MolasscaskBlankModel.CASE_OVERSIZE,
        MolasscaskBlankModel.CASE_TINY -> true
        else -> false
    }

    /**
     * 六类兜底登记表：案号、案名、是否可救回。
     * 为什么集中成表：归类口径要在一处可查，台账据此核对六类是否齐全；
     * 新增兜底类型时先登此表，再进 safeguard 分支。
     */
    fun caseRegistry(): List<Triple<Int, String, Boolean>> = listOf(
        Triple(MolasscaskBlankModel.CASE_EMPTY, "空蔗料", false),
        Triple(MolasscaskBlankModel.CASE_ZERO_SUGAR, "零含糖率", false),
        Triple(MolasscaskBlankModel.CASE_NEGATIVE, "负重量", true),
        Triple(MolasscaskBlankModel.CASE_ALL_NAN, "参数全 NaN", false),
        Triple(MolasscaskBlankModel.CASE_OVERSIZE, "极巨超上限", true),
        Triple(MolasscaskBlankModel.CASE_TINY, "极微低于下限", true)
    )

    /**
     * 兜底短注：一案一句，供台账抄写。
     * 理由：六类坏料各有处置去向，注记把案名、归一值与救回状态写成一句，
     * 下游不必再拼字段。
     */
    fun describe(model: MolasscaskBlankModel): String {
        val mark = if (model.recovered) "已救回" else "未救回"
        return "[${model.caseName}] 重量 ${model.weight}，含糖 ${model.sugarRatio}，$mark；${model.status}"
    }

    /**
     * 案名反查：案号到中文名；查不到返回未定类。
     * 用途：汇总表按案号计数后，回填案名照表抄写。
     */
    fun caseNameOf(caseCode: Int): String {
        return caseRegistry().firstOrNull { it.first == caseCode }?.second ?: "未定类"
    }

    /**
     * 是否为崩坏料：全 NaN 一类无法钳位，只能挂起重称。
     * 理由：崩坏料和钳位救回料处置不同，前者不能并入批次，
     * 排产时按此标记单独挑出。
     */
    fun isBroken(model: MolasscaskBlankModel): Boolean {
        return model.caseCode == MolasscaskBlankModel.CASE_ALL_NAN
    }

    /**
     * 中性默认模型：供调用方在尚未拿到称量时占位。
     * 为什么给显式默认：避免各处自造零值对象，口径统一从本处取。
     */
    fun defaultModel(): MolasscaskBlankModel = MolasscaskBlankModel(
        caseCode = MolasscaskBlankModel.CASE_ALL_NAN,
        caseName = "参数全 NaN",
        weight = MolasscaskBlankModel.DEFAULT_WEIGHT,
        sugarRatio = MolasscaskBlankModel.DEFAULT_SUGAR,
        status = "占位默认值，待称量填入",
        recovered = false,
        errorCode = MolasscaskBlankModel.CODE_BROKEN
    )

    /**
     * 救回料合计可入秤重量：仅累计 recovered 的模型归一重量。
     * 为什么在 Host 提供口径：救回判定标准在归类层，汇总层只求和，
     * 避免两处各写一遍救回条件导致口径漂移。
     */
    fun recoverableWeight(models: List<MolasscaskBlankModel>): Double {
        return models.filter { it.recovered }.sumOf { it.weight }
    }
}
