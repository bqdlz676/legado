package io.legado.app.core.text.layout.hairline

import kotlin.math.abs

/**
 * 一帧发丝线统计快照：线数、八类留痕次数、平均吸附位移、最大线宽、虚线段总数。
 *
 * 只读累加，不回写任何回执；口径与 [HairSnap] / [DottedResult] / [JoinResult] 同系。
 * 次数按回执逐条计数，本类不扫历史、不外推缺失输入。
 */
data class HairStats(
    val lineCount: Int,
    val invalidCount: Int,
    val zeroWidthCount: Int,
    val raisedCount: Int,
    val fatCount: Int,
    val overCapCount: Int,
    val looseCount: Int,
    val dedupCount: Int,
    val clampedCount: Int,
    val averagePhasePx: Float,
    val maxWidthPx: Int,
    val dashSegmentTotal: Int,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但没残余」。 */
        val Empty: HairStats = HairStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0f, 0, 0)

        /**
         * 累加器：逐根线 / 逐条虚线 / 一次交汇喂入，最后 [build] 出只读快照。
         * 可变状态只留在构造期，产出快照后不可回写。
         */
        class Builder {
            private var lines = 0
            private var invalid = 0
            private var zeroWidth = 0
            private var raised = 0
            private var fat = 0
            private var overCap = 0
            private var loose = 0
            private var dedup = 0
            private var clamped = 0
            private var phaseSum = 0f
            private var phaseCount = 0
            private var maxWidth = 0
            private var dashSegments = 0

            /** 累加一根吸附线：计数留痕、记相位位移与最大线宽。 */
            fun add(snap: HairSnap): Builder {
                lines += 1
                if (snap.invalid) invalid += 1
                if (snap.zeroWidth) zeroWidth += 1
                if (snap.raised) raised += 1
                if (snap.fat) fat += 1
                phaseSum += abs(snap.phase)
                phaseCount += 1
                if (snap.widthPx > maxWidth) maxWidth = snap.widthPx
                return this
            }

            /** 累加一条虚线：记超上限次数、段总数与相位钳制留痕。 */
            fun add(dotted: DottedResult): Builder {
                if (dotted.overCap) overCap += 1
                if (dotted.clamped) clamped += 1
                dashSegments += dotted.segmentCount
                return this
            }

            /** 累加一次交汇：记散列、去重与容差钳制留痕。 */
            fun add(join: JoinResult): Builder {
                loose += join.looseVerticalIndices.size + join.looseHorizontalIndices.size
                if (join.dedup) dedup += 1
                if (join.clamped) clamped += 1
                return this
            }

            /** 出只读快照；无相位样本时平均位移记 0，不拿 0 稀释。 */
            fun build(): HairStats {
                val averagePhase = if (phaseCount == 0) 0f else phaseSum / phaseCount
                return HairStats(
                    lineCount = lines,
                    invalidCount = invalid,
                    zeroWidthCount = zeroWidth,
                    raisedCount = raised,
                    fatCount = fat,
                    overCapCount = overCap,
                    looseCount = loose,
                    dedupCount = dedup,
                    clampedCount = clamped,
                    averagePhasePx = averagePhase,
                    maxWidthPx = maxWidth,
                    dashSegmentTotal = dashSegments,
                )
            }
        }

        /** 汇总一批快照：计数求和，最大线宽取峰值，平均位移按各快照算术平均。 */
        fun summarize(items: List<HairStats>): HairStats {
            if (items.isEmpty()) return Empty
            val phaseAvg = items.map { it.averagePhasePx }.average().toFloat()
            return HairStats(
                lineCount = items.sumOf { it.lineCount },
                invalidCount = items.sumOf { it.invalidCount },
                zeroWidthCount = items.sumOf { it.zeroWidthCount },
                raisedCount = items.sumOf { it.raisedCount },
                fatCount = items.sumOf { it.fatCount },
                overCapCount = items.sumOf { it.overCapCount },
                looseCount = items.sumOf { it.looseCount },
                dedupCount = items.sumOf { it.dedupCount },
                clampedCount = items.sumOf { it.clampedCount },
                averagePhasePx = phaseAvg,
                maxWidthPx = items.maxOf { it.maxWidthPx },
                dashSegmentTotal = items.sumOf { it.dashSegmentTotal },
            )
        }
    }
}
