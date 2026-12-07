package io.legado.app.core.host.rulestep

/**
 * 竖栏压印·栏宽步距主机。
 *
 * 按固定两栏测算每栏净宽，判定净宽是否小于字高而过窄，并给出建议栏距。
 *
 * 排版约定：
 * 1. 两栏余量 = 版心宽 − 栏距 − 2 × 线宽；净宽 = 余量 / 2，整除取整。
 * 2. 净宽严格小于字高判为过窄；相等不算过窄。
 * 3. 过窄时建议栏距 = 版心宽 − 2 × 字高 − 2 × 线宽，结果不为负；未过窄沿用原栏距。
 * 4. 余量为负时降级，净宽按零兜底，建议栏距取零。
 * 5. 纯 JVM：整数运算，Long 中间量，无平台依赖与协程，不读系统时钟。
 */
class RuleStepHost {

    /** 固定测算栏数。 */
    private val fixedColumns = 2

    /** 依据模型输入测算栏宽步距，返回四态之一。 */
    fun resolve(model: RuleStepModel): RuleStepState {
        val width = model.pageWidth
        val gutter = model.gutter
        val line = model.lineWidth
        val charHeight = model.charHeight

        if (width < 0L) {
            return RuleStepState.Failed("版心宽不能为负：pageWidth=$width")
        }
        if (gutter < 0L) {
            return RuleStepState.Failed("栏距不能为负：gutter=$gutter")
        }
        if (line < 0L) {
            return RuleStepState.Failed("线宽不能为负：lineWidth=$line")
        }
        if (charHeight < 0) {
            return RuleStepState.Failed("字高不能为负：charHeight=$charHeight")
        }

        if (width == 0L) {
            return RuleStepState.Empty("版心宽为零，栏宽基准无法成立：pageWidth=$width")
        }
        if (charHeight == 0) {
            return RuleStepState.Empty("字高为零，栏宽基准无法成立：charHeight=$charHeight")
        }

        val spare = width - gutter - fixedColumns.toLong() * line
        if (spare < 0L) {
            val stats = RuleStepStats(
                netWidth = 0L,
                charHeight = charHeight,
                tooNarrow = true,
                suggestedGutter = 0L,
                columnCount = fixedColumns
            )
            return RuleStepState.Degraded(stats, "两栏余量为负，净宽按零兜底")
        }

        val net = spare / fixedColumns.toLong()
        val tooNarrow = net < charHeight.toLong()
        val suggested = if (tooNarrow) {
            val free = width - fixedColumns.toLong() * charHeight.toLong() - fixedColumns.toLong() * line
            if (free > 0L) free else 0L
        } else {
            gutter
        }

        val stats = RuleStepStats(
            netWidth = net,
            charHeight = charHeight,
            tooNarrow = tooNarrow,
            suggestedGutter = suggested,
            columnCount = fixedColumns
        )
        return RuleStepState.Ready(stats)
    }
}
