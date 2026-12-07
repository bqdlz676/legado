package io.legado.app.core.host.meanderline

/**
 * 回纹边饰·线排主机。
 *
 * 由边宽与单元边长，给出可排单元个数、末单元余宽与是否需补半单元。
 *
 * 排版约定：
 * 1. 单元个数 = 边宽 / 边长（整除）；余宽 = 边宽 - 个数 × 边长。
 * 2. 余宽 > 0 且 余宽 × 2 ≥ 边长时，补半单元收口；不足半单元留隙。
 * 3. 中间量用 Long 防溢出；除法前先判零。
 * 4. 纯 JVM，无平台依赖与协程。
 */
class MeanderLineHost {

    /** 依据模型输入测算线排，返回四态之一。 */
    fun resolve(model: MeanderLineModel): MeanderLineState {
        val borderWidth = model.borderWidth

        if (borderWidth < 0L) {
            return MeanderLineState.Failed(
                "边宽不能为负：borderWidth=$borderWidth"
            )
        }
        if (model.unitSide < 0) {
            return MeanderLineState.Failed(
                "单元边长不能为负：unitSide=${model.unitSide}"
            )
        }
        if (borderWidth == 0L) {
            return MeanderLineState.Empty(
                "边宽为零，无回纹可排：borderWidth=0"
            )
        }
        val unitSide = model.unitSide
        if (unitSide == 0) {
            return MeanderLineState.Empty(
                "单元边长为零，无法整除：unitSide=0"
            )
        }

        if (unitSide.toLong() > borderWidth) {
            val remainder = borderWidth
            val halfNeeded = halfUnitNeeded(remainder, unitSide)
            val stats = MeanderLineStats(
                unitCount = 0,
                lastRemainder = remainder,
                needHalfUnit = halfNeeded
            )
            return MeanderLineState.Degraded(
                stats,
                "单个单元边长 $unitSide 超过边宽 $borderWidth，完整单元个数收缩为 0"
            )
        }

        val unitCount = (borderWidth / unitSide.toLong()).toInt()
        val remainder = borderWidth - unitCount.toLong() * unitSide.toLong()
        val halfNeeded = halfUnitNeeded(remainder, unitSide)
        val stats = MeanderLineStats(
            unitCount = unitCount,
            lastRemainder = remainder,
            needHalfUnit = halfNeeded
        )
        return MeanderLineState.Ready(stats)
    }

    /** 余宽达到半个边长（含恰为一半）即需补半单元；边长已先判正。 */
    private fun halfUnitNeeded(remainder: Long, unitSide: Int): Boolean {
        if (remainder <= 0L) return false
        return remainder * 2L >= unitSide.toLong()
    }
}
