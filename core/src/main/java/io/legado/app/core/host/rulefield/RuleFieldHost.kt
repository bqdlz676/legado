package io.legado.app.core.host.rulefield

/**
 * 竖栏压印·栏位测算主机。
 *
 * 由版心宽、栏距与名义栏宽推算可排栏数、末栏余宽，并判断余宽是否超过栏距一半、
 * 需要把余宽均摊到各栏。
 *
 * 排版约定：
 * 1. n 栏占用宽度 = n × 栏宽 + (n − 1) × 栏距；栏数取满足该式的最大整数。
 * 2. 余宽 = 版心宽 − 占用宽度，整数口径下恒不为负。
 * 3. 需均分判定：余宽 × 2 > 栏距，即余宽严格大于栏距一半；整除取半仅作展示。
 * 4. 一栏也放不下时降级为单栏兜底，余宽取整个版心宽。
 * 5. 纯 JVM：整数运算，Long 中间量，无平台依赖与协程，不读系统时钟。
 */
class RuleFieldHost {

    /** 依据模型输入测算栏位，返回四态之一。 */
    fun resolve(model: RuleFieldModel): RuleFieldState {
        val width = model.pageWidth
        val gutter = model.gutter
        val col = model.colWidth

        if (width < 0L) {
            return RuleFieldState.Failed("版心宽不能为负：pageWidth=$width")
        }
        if (gutter < 0L) {
            return RuleFieldState.Failed("栏距不能为负：gutter=$gutter")
        }
        if (col < 0L) {
            return RuleFieldState.Failed("名义栏宽不能为负：colWidth=$col")
        }

        if (width == 0L) {
            return RuleFieldState.Empty("版心宽为零，栏位无法成立：pageWidth=$width")
        }
        if (col == 0L) {
            return RuleFieldState.Empty("名义栏宽为零，栏位无法成立：colWidth=$col")
        }

        val denom = col + gutter
        val count = if (denom > 0L) {
            ((width + gutter) / denom).toInt()
        } else {
            0
        }

        if (count <= 0) {
            val stats = RuleFieldStats(
                columnCount = 1,
                remainder = width,
                nominalColWidth = col,
                gutter = gutter,
                halfGutter = gutter / 2L,
                needEvenlyDistribute = width * 2L > gutter
            )
            return RuleFieldState.Degraded(stats, "名义栏宽超出版心，按单栏兜底")
        }

        val occupied = count.toLong() * col + (count - 1).toLong() * gutter
        val remainder = width - occupied
        val halfGutter = gutter / 2L
        val needEven = remainder * 2L > gutter

        val stats = RuleFieldStats(
            columnCount = count,
            remainder = remainder,
            nominalColWidth = col,
            gutter = gutter,
            halfGutter = halfGutter,
            needEvenlyDistribute = needEven
        )
        return RuleFieldState.Ready(stats)
    }
}
