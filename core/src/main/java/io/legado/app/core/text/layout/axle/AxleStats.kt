package io.legado.app.core.text.layout.axle

/**
 * 卷轴轴头层统计快照：页数、十一类收口标记次数、平均可排面积、最小可排高、被压装饰数。
 *
 * 〔口径〕单条记录由一次规格 + 一次版心扣除 + 一批侧带 + 一次装饰裁决而成；汇总只累加
 * 计数与侧带数，可排面积取均值、可排高取最小值；空序列记 [Empty]，不除零。本快照只读，
 * 不回写排版。
 *
 * @property pageCount 记录页数。
 * @property invalidCount 规格 / 扣除任一非法的次数。
 * @property tooTallCount 两轴超半页、被压到各四分之一的次数。
 * @property clampedCount 留白负值被钳 0 的次数。
 * @property exhaustedCount 扣除后可排宽 / 高 ≤0 的次数。
 * @property shrunkCount 轴头 / 卷边被缩到保一行的次数。
 * @property noRollCount 无卷边、侧带保持常规侧的条数。
 * @property tooCloseCount 贴卷边且距边不大于留白的条数。
 * @property flippedCount 侧带左右互换的条数。
 * @property overlapCount 装饰区与正文相交的次数。
 * @property trimmedCount 装饰高度被压到不相交的次数。
 * @property noDecorCount 轴头太矮、本轮不出装饰的次数。
 * @property averageAreaPx 可排面积均值（px²）。
 * @property minAvailableHeightPx 可排高最小值（px）。
 * @property pressedDecorCount 被压裁过的装饰条数。
 */
data class AxleStats(
    val pageCount: Int,
    val invalidCount: Int,
    val tooTallCount: Int,
    val clampedCount: Int,
    val exhaustedCount: Int,
    val shrunkCount: Int,
    val noRollCount: Int,
    val tooCloseCount: Int,
    val flippedCount: Int,
    val overlapCount: Int,
    val trimmedCount: Int,
    val noDecorCount: Int,
    val averageAreaPx: Float,
    val minAvailableHeightPx: Float,
    val pressedDecorCount: Int,
) {

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AxleStats = AxleStats(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0f, 0f, 0,
        )

        /**
         * 单页快照：规格、扣除、侧带、装饰四路回执合并留痕。
         *
         * @param spec 本页轴头规格。
         * @param inset 本页版心扣除结果。
         * @param bands 本页落槽侧带回执。
         * @param decor 本页装饰裁决结果。
         */
        fun record(
            spec: AxleSpec,
            inset: AxleInset,
            bands: List<RolledBand>,
            decor: HeadDecor,
        ): AxleStats {
            val invalid = spec.invalid || inset.invalid
            val area = inset.rect.area
            val height = inset.rect.h
            return AxleStats(
                pageCount = 1,
                invalidCount = if (invalid) 1 else 0,
                tooTallCount = if (spec.tooTall) 1 else 0,
                clampedCount = if (spec.clamped) 1 else 0,
                exhaustedCount = if (inset.exhausted) 1 else 0,
                shrunkCount = if (inset.shrunk) 1 else 0,
                noRollCount = bands.count { it.noRoll },
                tooCloseCount = bands.count { it.tooClose },
                flippedCount = bands.count { it.flipped },
                overlapCount = if (decor.overlap) 1 else 0,
                trimmedCount = if (decor.trimmed) 1 else 0,
                noDecorCount = if (decor.noDecor) 1 else 0,
                averageAreaPx = area,
                minAvailableHeightPx = height,
                pressedDecorCount = if (decor.trimmed) 1 else 0,
            )
        }

        /** 汇总多条快照：计数 / 侧带数 / 压饰数累加，面积取均值、可排高取最小。 */
        fun aggregate(records: List<AxleStats>): AxleStats {
            if (records.isEmpty()) return Empty
            val n = records.size
            val areaSum = records.sumOf { it.averageAreaPx.toDouble() }.toFloat()
            return AxleStats(
                pageCount = n,
                invalidCount = records.sumOf { it.invalidCount },
                tooTallCount = records.sumOf { it.tooTallCount },
                clampedCount = records.sumOf { it.clampedCount },
                exhaustedCount = records.sumOf { it.exhaustedCount },
                shrunkCount = records.sumOf { it.shrunkCount },
                noRollCount = records.sumOf { it.noRollCount },
                tooCloseCount = records.sumOf { it.tooCloseCount },
                flippedCount = records.sumOf { it.flippedCount },
                overlapCount = records.sumOf { it.overlapCount },
                trimmedCount = records.sumOf { it.trimmedCount },
                noDecorCount = records.sumOf { it.noDecorCount },
                averageAreaPx = areaSum / n,
                minAvailableHeightPx = records.minOf { it.minAvailableHeightPx },
                pressedDecorCount = records.sumOf { it.pressedDecorCount },
            )
        }
    }
}
