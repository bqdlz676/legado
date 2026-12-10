package io.legado.app.core.host.millstonepairblank

/**
 * 兜底统计件：按七档（六兜底 + 正常）累加命中次数；不手写 copy/equals/hashCode。
 * 单列统计件便于上层看哪一类坏输入最常出现，指导边界补全。
 */
data class BlankStats(
    val outcomeCount: Int,
    val emptyWheelCount: Int,
    val zeroDiameterCount: Int,
    val negativeHeadCount: Int,
    val allNaNCount: Int,
    val overflowCount: Int,
    val underflowCount: Int,
    val nominalCount: Int,
    val lastKindLabel: String
) {

    /** 快照出口：返回自身副本，外部改不到内部字段。 */
    fun snapshot(): BlankStats = this.copy()

    /** 兜底命中总数：六档之和；正常条目不计入兜底。 */
    fun fallbackCount(): Int {
        return emptyWheelCount + zeroDiameterCount + negativeHeadCount +
            allNaNCount + overflowCount + underflowCount
    }

    /** 是否全为正常条目：兜底计数为 0 即正常；空基线也算正常，不误报坏输入。 */
    fun allNominal(): Boolean = fallbackCount() == 0

    /** 兜底命中率：兜底档 / 总命中；总数为 0 记 0，防除零。 */
    fun fallbackRate(): Double {
        if (outcomeCount == 0) return 0.0
        return fallbackCount().toDouble() / outcomeCount
    }

    /** 正常条目数：与兜底计数分开记，便于看坏输入占比。 */
    fun nominalHits(): Int = nominalCount

    /** 最近命中类别注记：空基线回空串，不造占位类别。 */
    fun lastLabel(): String = lastKindLabel

    companion object {
        /** 空态基线：计数全 0，最近类别空串；兜底路径都拿它，不造 null。 */
        val Empty = BlankStats(0, 0, 0, 0, 0, 0, 0, 0, "")

        /** 由单次兜底结果起一份统计：对应档计数加 1，最近类别记本次。 */
        fun fromOutcome(outcome: BlankOutcome): BlankStats {
            return when (outcome.kind) {
                BlankKind.EmptyWheel -> base(outcome, emptyWheelCount = 1)
                BlankKind.ZeroDiameter -> base(outcome, zeroDiameterCount = 1)
                BlankKind.NegativeHead -> base(outcome, negativeHeadCount = 1)
                BlankKind.AllNaN -> base(outcome, allNaNCount = 1)
                BlankKind.Overflow -> base(outcome, overflowCount = 1)
                BlankKind.Underflow -> base(outcome, underflowCount = 1)
                BlankKind.Nominal -> base(outcome, nominalCount = 1)
            }
        }

        private fun base(
            outcome: BlankOutcome,
            emptyWheelCount: Int = 0,
            zeroDiameterCount: Int = 0,
            negativeHeadCount: Int = 0,
            allNaNCount: Int = 0,
            overflowCount: Int = 0,
            underflowCount: Int = 0,
            nominalCount: Int = 0
        ): BlankStats {
            return BlankStats(
                outcomeCount = 1,
                emptyWheelCount = emptyWheelCount,
                zeroDiameterCount = zeroDiameterCount,
                negativeHeadCount = negativeHeadCount,
                allNaNCount = allNaNCount,
                overflowCount = overflowCount,
                underflowCount = underflowCount,
                nominalCount = nominalCount,
                lastKindLabel = outcome.kind.label
            )
        }

        /** 合并两份统计：各档计数逐项相加；最近类别取后并入的一份。 */
        fun merge(a: BlankStats, b: BlankStats): BlankStats {
            return BlankStats(
                outcomeCount = a.outcomeCount + b.outcomeCount,
                emptyWheelCount = a.emptyWheelCount + b.emptyWheelCount,
                zeroDiameterCount = a.zeroDiameterCount + b.zeroDiameterCount,
                negativeHeadCount = a.negativeHeadCount + b.negativeHeadCount,
                allNaNCount = a.allNaNCount + b.allNaNCount,
                overflowCount = a.overflowCount + b.overflowCount,
                underflowCount = a.underflowCount + b.underflowCount,
                nominalCount = a.nominalCount + b.nominalCount,
                lastKindLabel = b.lastKindLabel
            )
        }
    }
}
