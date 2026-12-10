package io.legado.app.core.host.inkstickform

/**
 * 墨锭形制统计：汇总、均值、极值与大小锭分档。
 *
 * 为什么统计层只接 [FormSuccess]：失败锭的数据不参与工艺汇总，
 * 避免越界碎料把均值拉偏；需要统计失败笔数时由调用方按错误码另行计数。
 *
 * 除零闸口：所有均值分母先判空列表，空表一律返回零值摘要，不产生 Inf。
 */
class InkstickFormStats {

    /** 锭体体积分档：小锭、中锭、大锭，阈值见 [bandOf] */
    enum class SizeBand(
        /** 分档中文名 */
        val label: String
    ) {
        /** 小锭：体积偏小，多用于小件书写 */
        SMALL("小锭"),

        /** 中锭：常用规格 */
        MEDIUM("中锭"),

        /** 大锭：体积偏大，多用于储墨与馈赠 */
        LARGE("大锭")
    }

    /**
     * 一批锭体的汇总摘要。
     * 字段全部为非空 Double/Int；空批时数值字段为 0.0、计数为 0，便于上层直接渲染。
     */
    data class FormStatsSummary(
        /** 入列统计的合法锭数 */
        val count: Int,
        /** 合计体积（cm³） */
        val totalVolumeCm3: Double,
        /** 平均单锭体积（cm³）；空批为 0.0 */
        val avgVolumeCm3: Double,
        /** 合计锭重（g） */
        val totalWeightGram: Double,
        /** 合计烟料用量（g） */
        val totalSootGram: Double,
        /** 合计磨墨出墨量（ml） */
        val totalYieldMl: Double,
        /** 合计可磨次数 */
        val totalGrindRounds: Int,
        /** 单锭体积最大值（cm³）；空批为 0.0 */
        val maxVolumeCm3: Double,
        /** 单锭体积最小值（cm³）；空批为 0.0 */
        val minVolumeCm3: Double,
        /** 三档锭型分布，缺项补零 */
        val bands: Map<SizeBand, Int>
    )

    /**
     * 直接汇总成功结果列表。
     * 适用条件：列表元素均为通过 Host 校验的 [FormSuccess]；
     * 列表可为空，空批返回零值摘要。
     */
    fun summarize(successes: List<FormSuccess>): FormStatsSummary {
        if (successes.isEmpty()) {
            return emptySummary()
        }
        val totalVolume = successes.sumOf { it.volumeCm3 }
        val totalWeight = successes.sumOf { it.stickWeightGram }
        val totalSoot = successes.sumOf { it.sootMassGram }
        val totalYield = successes.sumOf { it.inkYieldMl }
        val totalRounds = successes.sumOf { it.grindRounds }
        val maxVolume = successes.maxOf { it.volumeCm3 }
        val minVolume = successes.minOf { it.volumeCm3 }
        val bands = emptyBands().toMutableMap()
        for (item in successes) {
            val band = bandOf(item.volumeCm3)
            bands[band] = (bands[band] ?: 0) + 1
        }
        // 分母 count 已在上一步判空，此处除法不可能除零
        val avgVolume = totalVolume / successes.size
        return FormStatsSummary(
            count = successes.size,
            totalVolumeCm3 = totalVolume,
            avgVolumeCm3 = avgVolume,
            totalWeightGram = totalWeight,
            totalSootGram = totalSoot,
            totalYieldMl = totalYield,
            totalGrindRounds = totalRounds,
            maxVolumeCm3 = maxVolume,
            minVolumeCm3 = minVolume,
            bands = bands.toMap()
        )
    }

    /**
     * 从封装结果列表中筛出成功锭再汇总。
     * 为什么提供这个入口：批处理链路常直接收集 [FormResult]，
     * 失败笔在此被自然剔除，不需要调用方先做一遍过滤器。
     */
    fun summarizeResults(results: List<FormResult>): FormStatsSummary {
        val oks = results.filterIsInstance<FormResult.Ok>().map { it.data }
        return summarize(oks)
    }

    /**
     * 平均单锭烟料用量（g）。
     * 适用条件：仅在非空列表上有意义；空表返回 0.0，不抛异常。
     */
    fun averageSootPerStick(successes: List<FormSuccess>): Double {
        if (successes.isEmpty()) {
            return 0.0
        }
        return successes.sumOf { it.sootMassGram } / successes.size
    }

    /**
     * 平均单锭出墨量（ml）。
     * 口径与 [averageSootPerStick] 一致：空表零值，非空表按锭数均分。
     */
    fun averageYieldPerStick(successes: List<FormSuccess>): Double {
        if (successes.isEmpty()) {
            return 0.0
        }
        return successes.sumOf { it.inkYieldMl } / successes.size
    }

    /**
     * 烟料占出墨量的折算比（g/ml）。
     * 为什么需要这个比值：工序注记常按“每毫升墨汁耗烟多少克”核对烟耗台账；
     * 分母为合计出墨量，先判零，出墨量为零的批次返回 0.0 兜底。
     */
    fun sootPerYieldRatio(successes: List<FormSuccess>): Double {
        val totalYield = successes.sumOf { it.inkYieldMl }
        if (totalYield <= 0.0) {
            return 0.0
        }
        return successes.sumOf { it.sootMassGram } / totalYield
    }

    /** 平均单锭重量（g）；空表返回 0.0，分母先判空 */
    fun averageWeightPerStick(successes: List<FormSuccess>): Double {
        if (successes.isEmpty()) {
            return 0.0
        }
        return successes.sumOf { it.stickWeightGram } / successes.size
    }

    /** 平均单锭可磨次数；空表返回 0，次数为整数不取小数 */
    fun averageRoundsPerStick(successes: List<FormSuccess>): Double {
        if (successes.isEmpty()) {
            return 0.0
        }
        return successes.sumOf { it.grindRounds }.toDouble() / successes.size
    }

    /**
     * 指定锭型档的占比（0–1）。
     * 分母为入列锭数；空批返回 0.0，不做除零。
     */
    fun bandRatio(summary: FormStatsSummary, band: SizeBand): Double {
        if (summary.count == 0) {
            return 0.0
        }
        return (summary.bands[band] ?: 0).toDouble() / summary.count
    }

    /**
     * 数量最多的锭型档；空批返回中锭作默认档。
     * 为什么给默认档：上层渲染需要一个确定落点，不空悬。
     */
    fun dominantBand(summary: FormStatsSummary): SizeBand {
        if (summary.count == 0) {
            return SizeBand.MEDIUM
        }
        return summary.bands.maxByOrNull { it.value }?.key ?: SizeBand.MEDIUM
    }

    /**
     * 按体积归锭型档。
     * 阈值：小于 30 cm³ 为小锭，30–120 cm³ 为中锭，超过 120 cm³ 为大锭；
     * 边界 30 归中锭、120 归大锭，归高档理由是达到该体积即按相应规格备料。
     */
    fun bandOf(volumeCm3: Double): SizeBand = when {
        volumeCm3 < SMALL_MAX -> SizeBand.SMALL
        volumeCm3 < LARGE_MIN -> SizeBand.MEDIUM
        else -> SizeBand.LARGE
    }

    /** 空批零值摘要：固定结构，保证上层取到的对象字段齐全、无 null。 */
    private fun emptySummary(): FormStatsSummary = FormStatsSummary(
        count = 0,
        totalVolumeCm3 = 0.0,
        avgVolumeCm3 = 0.0,
        totalWeightGram = 0.0,
        totalSootGram = 0.0,
        totalYieldMl = 0.0,
        totalGrindRounds = 0,
        maxVolumeCm3 = 0.0,
        minVolumeCm3 = 0.0,
        bands = emptyBands()
    )

    /** 三档固定补零的分布表，避免上层遇到缺键再判空 */
    private fun emptyBands(): Map<SizeBand, Int> = SizeBand.values().associateWith { 0 }

    companion object {
        /** 小锭上限（cm³）：达到 30 即升中锭 */
        const val SMALL_MAX = 30.0

        /** 大锭下限（cm³）：达到 120 即归大锭 */
        const val LARGE_MIN = 120.0
    }
}
