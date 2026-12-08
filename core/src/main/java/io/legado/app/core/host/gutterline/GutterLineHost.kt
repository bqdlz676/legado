package io.legado.app.core.host.gutterline

/**
 * 每页行数测算主机。
 *
 * 由版心高、行高与段间距，给出每页可容纳行数、末行余量与是否溢出。
 *
 * 排版约定：
 * 1. 行进步长 = 行高 + 段间距；段间距按每行保守计提，避免段落交界处溢出。
 * 2. 容量 = 版心高 / 步长（整除）；余量 = 版心高 - 容量 × 步长。
 * 3. 中间量用 Long 防溢出；除法前先判零。
 * 4. 纯 JVM，无平台依赖与协程。
 */
class GutterLineHost {

    /** 依据模型输入测算本页行数，返回四态之一。
     * 先把非法几何与非正行距收口到失败/空态，再按步长进取容量，避免除零与负余量进入测算。 */
    fun resolve(model: GutterLineModel): GutterLineState {
        val areaHeight = model.areaHeight

        if (areaHeight <= 0L) {
            return GutterLineState.Failed(
                "版心高必须为正：areaHeight=$areaHeight"
            )
        }
        if (model.paraSpacing < 0) {
            return GutterLineState.Failed(
                "段间距不能为负：paraSpacing=${model.paraSpacing}"
            )
        }
        if (model.contentLines < 0) {
            return GutterLineState.Failed(
                "正文行数不能为负：contentLines=${model.contentLines}"
            )
        }

        val lineHeight = model.lineHeight
        if (lineHeight <= 0) {
            return GutterLineState.Empty(
                "行高为零或为负，行距无法成立：lineHeight=$lineHeight"
            )
        }

        val pitch = step(lineHeight, model.paraSpacing)

        if (pitch > areaHeight) {
            // 降级：单步即超过版心高。行高本身放得下就保留 1 行，否则 0 行；
            // 余量只计行高与版心高的差值，步长中多出来的段间距不计入余量。
            val capacity = if (lineHeight.toLong() <= areaHeight) 1 else 0
            val remainder = remainderAfter(areaHeight, lineHeight)
            val overflow = model.contentLines > capacity
            val stats = GutterLineStats(
                linesPerPage = capacity,
                lastLineRemainder = remainder,
                overflow = overflow
            )
            return GutterLineState.Degraded(
                stats,
                "单步步长 $pitch 超出版心高 $areaHeight，容量收缩为 $capacity 行"
            )
        }

        val capacity = (areaHeight / pitch).toInt()
        val remainder = areaHeight - capacity.toLong() * pitch
        val overflow = model.contentLines > capacity
        val stats = GutterLineStats(
            linesPerPage = capacity,
            lastLineRemainder = remainder,
            overflow = overflow
        )
        return GutterLineState.Ready(stats)
    }

    /** 单步推进距离：行高与段间距之和，Long 中间量防溢出。 */
    private fun step(lineHeight: Int, paraSpacing: Int): Long {
        return lineHeight.toLong() + paraSpacing.toLong()
    }

    /** 单行放不下时的余量：版心高减行高，差值为负则归零，不允许报负余量。 */
    private fun remainderAfter(areaHeight: Long, lineHeight: Int): Long {
        val raw = areaHeight - lineHeight.toLong()
        return if (raw < 0L) 0L else raw
    }
}
