package io.legado.app.core.host.brushwasherform

/**
 * 笔洗形制聚合统计宿主。
 * 口径：只统计 errorCode == OK 的合法条目；非法条目单独计数留痕，不进入均值与分档。
 * 所有聚合在空列表下返回零值确定对象，禁止除零、禁止抛异常。
 */

/** 容水量分档（mL）：小 / 中 / 大三档，用于形制批次分布注记。 */
enum class CapacityTier {
    /** 蓄水量不足 60 mL，仅够润一支小笔。 */
    LOW,

    /** 蓄水量 60–200 mL，日常洗笔区间。 */
    MID,

    /** 蓄水量超过 200 mL，可并置多笔。 */
    HIGH
}

/**
 * 形制批次聚合结果。
 * @param totalCount 收到的条目总数（含非法）
 * @param validCount 可参与聚合的合法条目数
 * @param invalidCount 非法条目数（浮点不可信 / 量程越界 / 关系不成立等）
 * @param totalCapacityMl 合法条目容水量之和
 * @param averageCapacityMl 合法条目平均容水量；无合法条目时为 0
 * @param maxBrushCount 合法条目中可容笔支数的最大值；无合法条目时为 0
 * @param averageRimSlope 合法条目平均内缘坡度；无合法条目时为 0
 * @param tierCounts 容水量三档各自的合法条目数
 * @param smallCount 小洗数量，mediumCount 中洗，largeCount 大洗
 */
data class BrushWasherStatsSnapshot(
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val totalCapacityMl: Double,
    val averageCapacityMl: Double,
    val maxBrushCount: Int,
    val averageRimSlope: Double,
    val tierCounts: Map<CapacityTier, Int>,
    val smallCount: Int,
    val mediumCount: Int,
    val largeCount: Int
)

object BrushWasherStats {

    private const val LOW_CAPACITY_ML = 60.0
    private const val HIGH_CAPACITY_ML = 200.0

    /** 容水量分档：阈值固定，与单条形制判定解耦，便于后续调参只改本处。 */
    private fun capacityTier(capacityMl: Double): CapacityTier = when {
        capacityMl < LOW_CAPACITY_ML -> CapacityTier.LOW
        capacityMl > HIGH_CAPACITY_ML -> CapacityTier.HIGH
        else -> CapacityTier.MID
    }

    /**
     * 批次聚合主入口。
     * 均值分母先用 validCount 判断，为零直接返回零值，避免出现 0/0 的 NaN。
     * 分档计数在一次遍历中完成，避免重复遍历列表带来的二阶开销。
     */
    fun summarize(forms: List<BrushWasherForm>): BrushWasherStatsSnapshot {
        val total = forms.size
        val valid = forms.filter { BrushWasherHost.isUsable(it) }
        val invalid = total - valid.size

        if (valid.isEmpty()) {
            return BrushWasherStatsSnapshot(
                totalCount = total,
                validCount = 0,
                invalidCount = invalid,
                totalCapacityMl = 0.0,
                averageCapacityMl = 0.0,
                maxBrushCount = 0,
                averageRimSlope = 0.0,
                tierCounts = emptyMap(),
                smallCount = 0,
                mediumCount = 0,
                largeCount = 0
            )
        }

        val totalCapacity = valid.sumOf { it.capacityMl }
        val avgCapacity = totalCapacity / valid.size
        val maxBrush = valid.maxOf { it.brushCount }
        val avgSlope = valid.sumOf { it.rimSlope } / valid.size

        val tierCounts = CapacityTier.values().associateWith { tier ->
            valid.count { capacityTier(it.capacityMl) == tier }
        }
        val small = valid.count { it.sizeTier == WasherSizeTier.SMALL }
        val medium = valid.count { it.sizeTier == WasherSizeTier.MEDIUM }
        val large = valid.count { it.sizeTier == WasherSizeTier.LARGE }

        return BrushWasherStatsSnapshot(
            totalCount = total,
            validCount = valid.size,
            invalidCount = invalid,
            totalCapacityMl = totalCapacity,
            averageCapacityMl = avgCapacity,
            maxBrushCount = maxBrush,
            averageRimSlope = avgSlope,
            tierCounts = tierCounts,
            smallCount = small,
            mediumCount = medium,
            largeCount = large
        )
    }

    /** 批次平均腹径余量（cm）：只在合法条目上求均值，反映整批器壁外敞程度。 */
    fun averageBellyAllowance(forms: List<BrushWasherForm>): Double {
        val valid = forms.filter { BrushWasherHost.isUsable(it) }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.bellyAllowanceCm } / valid.size
    }

    /** 批次最常用口径分级；空批次返回 MEDIUM 作中性占位，避免调用方拿到 null。 */
    fun dominantTier(forms: List<BrushWasherForm>): WasherSizeTier {
        val valid = forms.filter { BrushWasherHost.isUsable(it) }
        if (valid.isEmpty()) return WasherSizeTier.MEDIUM
        val bySmall = valid.count { it.sizeTier == WasherSizeTier.SMALL }
        val byMedium = valid.count { it.sizeTier == WasherSizeTier.MEDIUM }
        val byLarge = valid.count { it.sizeTier == WasherSizeTier.LARGE }
        return when {
            byLarge >= byMedium && byLarge >= bySmall -> WasherSizeTier.LARGE
            byMedium >= bySmall -> WasherSizeTier.MEDIUM
            else -> WasherSizeTier.SMALL
        }
    }

    /** 批次容水量极差：最大容水量减最小容水量；空批次为 0。 */
    fun capacitySpread(forms: List<BrushWasherForm>): Double {
        val valid = forms.filter { BrushWasherHost.isUsable(it) }
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.capacityMl } - valid.minOf { it.capacityMl }
    }

    /** 批次笔数中位数：条目数为偶时取中间两笔数的较小值，保证结果为确定整数。 */
    fun medianBrushCount(forms: List<BrushWasherForm>): Int {
        val valid = forms.filter { BrushWasherHost.isUsable(it) }
        if (valid.isEmpty()) return 0
        val sorted = valid.map { it.brushCount }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else sorted[mid - 1]
    }

    /** 口径分级占比表；无合法条目时三档占比全 0，避免除零。 */
    fun tierShare(forms: List<BrushWasherForm>): Map<WasherSizeTier, Double> {
        val valid = forms.filter { BrushWasherHost.isUsable(it) }
        if (valid.isEmpty()) return WasherSizeTier.values().associateWith { 0.0 }
        return WasherSizeTier.values().associateWith { tier ->
            valid.count { it.sizeTier == tier }.toDouble() / valid.size
        }
    }
}
