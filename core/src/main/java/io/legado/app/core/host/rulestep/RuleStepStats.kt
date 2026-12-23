package io.legado.app.core.host.rulestep

/**
 * 栏宽步距测算结果。
 *
 * netWidth：每栏净宽（扣去栏距与两栏线宽后两栏平分，整数整除）；
 * charHeight：输入字高基准；tooNarrow：净宽是否小于字高；
 * suggestedGutter：建议栏距，过窄时按让出字高与线宽后的余量给出，不为负；
 * columnCount：固定测算栏数。
 */
data class RuleStepStats(
    val netWidth: Long,
    val charHeight: Int,
    val tooNarrow: Boolean,
    val suggestedGutter: Long,
    val columnCount: Int
)
