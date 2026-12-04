package io.legado.app.core.text.layout.running

/**
 * 页眉页脚层统计快照：页数、六类收口标记次数、可用高均值 / 最小值、被关掉的页带数。
 *
 * 〔口径〕单条记录由一次页带 + 一次版心扣除 + 一次分区 + 一次汉字页码而成；汇总只累加
 * 计数与关带数，可用高取均值与最小；空序列记 [Empty]，不除零。本快照只读，不回写排版。
 *
 * @property pageCount 记录页数。
 * @property invalidCount 判非法的次数（页带 / 扣除 / 分区任一非法）。
 * @property suppressedCount 页带被开关关掉的记录次数。
 * @property clampedCount 发生钳制的次数（呼吸 / 负可用高 / 页号越界任一）。
 * @property starvedCount 版心挤不下最小正文高的次数。
 * @property mirroredCount 偶数页镜像分区的次数。
 * @property overCapCount 页码超上限回落数字的次数。
 * @property averageAvailableHeightPx 正文可用高均值（px）。
 * @property minAvailableHeightPx 正文可用高最小值（px）。
 * @property suppressedBandCount 累计被关掉的页带条数（0 / 1 / 2 每页）。
 */
data class RunningStats(
    val pageCount: Int,
    val invalidCount: Int,
    val suppressedCount: Int,
    val clampedCount: Int,
    val starvedCount: Int,
    val mirroredCount: Int,
    val overCapCount: Int,
    val averageAvailableHeightPx: Float,
    val minAvailableHeightPx: Float,
    val suppressedBandCount: Int,
) {

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RunningStats = RunningStats(0, 0, 0, 0, 0, 0, 0, 0f, 0f, 0)

        /**
         * 单次快照。
         *
         * @param band 本次页带规格。
         * @param reserve 本次版心扣除结果。
         * @param slice 本次页眉分区结果。
         * @param han 本次汉字页码结果。
         */
        fun record(
            band: RunningBand,
            reserve: Reserve,
            slice: Slice,
            han: HanPage,
        ): RunningStats {
            val invalid = band.invalid || reserve.invalid || slice.invalid
            val clamped = band.clamped || reserve.clamped || slice.clamped
            val available = reserve.availableHeightPx
            return RunningStats(
                pageCount = 1,
                invalidCount = if (invalid) 1 else 0,
                suppressedCount = if (band.suppressed) 1 else 0,
                clampedCount = if (clamped) 1 else 0,
                starvedCount = if (reserve.starved) 1 else 0,
                mirroredCount = if (slice.mirrored) 1 else 0,
                overCapCount = if (han.overCap) 1 else 0,
                averageAvailableHeightPx = available,
                minAvailableHeightPx = available,
                suppressedBandCount = band.suppressedBandCount,
            )
        }

        /** 汇总多条快照：计数 / 关带数累加，可用高取均值与最小。 */
        fun aggregate(records: List<RunningStats>): RunningStats {
            if (records.isEmpty()) return Empty
            val n = records.size
            val sum = records.sumOf { it.averageAvailableHeightPx.toDouble() }.toFloat()
            return RunningStats(
                pageCount = n,
                invalidCount = records.sumOf { it.invalidCount },
                suppressedCount = records.sumOf { it.suppressedCount },
                clampedCount = records.sumOf { it.clampedCount },
                starvedCount = records.sumOf { it.starvedCount },
                mirroredCount = records.sumOf { it.mirroredCount },
                overCapCount = records.sumOf { it.overCapCount },
                averageAvailableHeightPx = sum / n,
                minAvailableHeightPx = records.minOf { it.minAvailableHeightPx },
                suppressedBandCount = records.sumOf { it.suppressedBandCount },
            )
        }
    }
}
