package io.legado.app.core.host.fringeblank

import io.legado.app.core.host.fringeblank.FringeBlankCode.RECOVERED
import io.legado.app.core.host.fringeblank.FringeBlankKind.ALL_NAN
import io.legado.app.core.host.fringeblank.FringeBlankKind.EMPTY_WIDTH
import io.legado.app.core.host.fringeblank.FringeBlankKind.NEGATIVE_HEIGHT
import io.legado.app.core.host.fringeblank.FringeBlankKind.OVERSIZE
import io.legado.app.core.host.fringeblank.FringeBlankKind.UNDERSIZE
import io.legado.app.core.host.fringeblank.FringeBlankKind.ZERO_DENSITY

/**
 * Stats：批量归集兜底结果。
 * 纯函数、幂等；kindCounts 顺序固定为六类，下标 0..5 对应类别 1..6。
 * 空列表返回全零归集，不抛异常。
 */
class FringeBlankStats {

    /** 类别顺序常量：与 Model 中六类一一对应，归集与测试都按此下标读取。 */
    private val kinds = listOf(
        EMPTY_WIDTH,
        ZERO_DENSITY,
        NEGATIVE_HEIGHT,
        ALL_NAN,
        OVERSIZE,
        UNDERSIZE
    )

    /**
     * 汇总入口：逐条调用 Host 兜底后计数。
     * 恢复与未恢复分别计数；recoveryRate 为恢复条数除以总条数，空批为 0 不除零。
     * kindPercentages 为各类占总量比例，和为 1。
     */
    fun summarize(inputs: List<FringeBlankInput>): FringeBlankTally {
        if (inputs.isEmpty()) {
            return emptyTally()
        }

        val host = FringeBlankHost()
        val counts = MutableList(6) { 0 }
        var recovered = 0
        var rejected = 0

        for (input in inputs) {
            val result = host.resolve(input)
            val index = kinds.indexOf(result.kind)
            if (index >= 0) {
                counts[index]++
            }
            if (result.fallbackCode == RECOVERED) {
                recovered++
            } else {
                rejected++
            }
        }

        val percentages = counts.map { it.toDouble() / inputs.size }
        val recoveryRate = recovered.toDouble() / inputs.size

        return FringeBlankTally(
            totalCount = inputs.size,
            recoveredCount = recovered,
            rejectedCount = rejected,
            recoveryRate = recoveryRate,
            kindCounts = counts,
            kindPercentages = percentages
        )
    }

    /** 空态兜底：计数、占比、恢复率全部为零。 */
    private fun emptyTally(): FringeBlankTally {
        return FringeBlankTally(
            totalCount = 0,
            recoveredCount = 0,
            rejectedCount = 0,
            recoveryRate = 0.0,
            kindCounts = List(6) { 0 },
            kindPercentages = List(6) { 0.0 }
        )
    }
}
