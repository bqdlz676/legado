package io.legado.app.core.host.meandergap

/**
 * 回纹边饰·间隙主机。
 *
 * 由单元间隙与线宽，判断是否粘连、给出建议隙与单格总占宽。
 *
 * 排版约定：
 * 1. 粘连判据：隙 ≤ 线宽；安全隙 = 线宽 + 1，保证隙严格大于线宽。
 * 2. 单格占宽 = 线宽 + 间隙，中间量用 Long 防溢出。
 * 3. 线宽先判零与负，负数先于空态拦截。
 * 4. 纯 JVM，无平台依赖与协程。
 */
class MeanderGapHost {

    /** 依据模型输入测算间隙，返回四态之一。 */
    fun resolve(model: MeanderGapModel): MeanderGapState {
        if (model.gap < 0) {
            return MeanderGapState.Failed(
                "单元间隙不能为负：gap=${model.gap}"
            )
        }
        if (model.lineWidth < 0) {
            return MeanderGapState.Failed(
                "线宽不能为负：lineWidth=${model.lineWidth}"
            )
        }

        val lineWidth = model.lineWidth
        if (lineWidth == 0) {
            return MeanderGapState.Empty(
                "线宽为零，间隙参照系无法成立：lineWidth=0"
            )
        }

        val gap = model.gap
        val stuck = gap <= lineWidth
        val suggestedGap = if (stuck) lineWidth + 1 else gap
        val totalOccupiedWidth = lineWidth.toLong() + gap.toLong()
        val stats = MeanderGapStats(
            stuck = stuck,
            suggestedGap = suggestedGap,
            totalOccupiedWidth = totalOccupiedWidth
        )

        if (stuck) {
            return MeanderGapState.Degraded(
                stats,
                "间隙 $gap 不大于线宽 $lineWidth，笔画粘连，建议隙加宽至 $suggestedGap"
            )
        }
        return MeanderGapState.Ready(stats)
    }
}
