package io.legado.app.core.host.skeinbreakblank

/**
 * 兜底归一结果：所有字段非空、取值确定，调用方可直接落库或展示。
 *
 * @param caseCode 命中的兜底场景 code，与 [SkeinBreakCase.code] 对齐。
 * @param recoveredCount 归一后的茧数，恒在 0 至上限之间。
 * @param recoveredRate 归一后的茧层率，恒在 [0.0, 1.0]。
 * @param recoveredCircumference 归一后的周长，恒为正且在上下界内。
 * @param recoveredTarget 归一后的目标长，恒非负且不超上限。
 * @param replacedFields 被收口或回退的字段名清单，便于审计追溯。
 * @param deterministic 是否为确定对象；本包恒为 true，留作契约字段。
 * @param note 兜底处置说明。
 */
data class SkeinBreakDossier(
    val caseCode: String,
    val recoveredCount: Int,
    val recoveredRate: Double,
    val recoveredCircumference: Double,
    val recoveredTarget: Double,
    val replacedFields: List<String>,
    val deterministic: Boolean,
    val note: String
) {

    companion object {
        /** 统一工厂：deterministic 写死 true，避免各分支漏填。 */
        fun of(
            kase: SkeinBreakCase,
            count: Int,
            rate: Double,
            circumference: Double,
            target: Double,
            replaced: List<String>,
            note: String
        ): SkeinBreakDossier =
            SkeinBreakDossier(
                caseCode = kase.code,
                recoveredCount = count,
                recoveredRate = rate,
                recoveredCircumference = circumference,
                recoveredTarget = target,
                replacedFields = replaced,
                deterministic = true,
                note = note
            )
    }

    /** 是否有字段被兜底改写。 */
    val hasReplacement: Boolean
        get() = replacedFields.isNotEmpty()
}
