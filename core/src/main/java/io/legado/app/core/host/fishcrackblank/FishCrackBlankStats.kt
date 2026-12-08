package io.legado.app.core.host.fishcrackblank

/**
 * 兜底情形汇总注记（fishcrackblank Stats）。
 *
 * Stats 对一批兜底结果计数、估算安全腔体积并给出类别文字；
 * 不回改入参，空批次各计数为 0，返回确定对象。
 */

/** 单条兜底注记。 */
data class FishCrackBlankStatItem(
    val categoryLabel: String,
    val isFallback: Boolean,
    val safeCavityVolume: Double
)

/** 批次汇总结果。 */
data class FishCrackBlankBatchStats(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val highSeverityCount: Int,
    val mildSeverityCount: Int,
    val categoryCounts: Map<String, Int>,
    val averageSafeVolume: Double
)

/** 兜底汇总入口。 */
class FishCrackBlankStats {

    /** 兜底率：触发兜底的条数占批次比；空批次返回 0。 */
    fun fallbackRate(models: List<FishCrackBlankModel>): Double {
        if (models.isEmpty()) {
            return 0.0
        }
        return models.count { it.isFallback }.toDouble() / models.size
    }

    /**
     * 估算安全腔体积（立方毫米）。
     *
     * 椭球近似 V = π/6 · 腹径² · 膛深，与形制包口径一致；
     * 腹径或膛深非正返回 0，防除零与负体积。
     */
    fun safeCavityVolume(model: FishCrackBlankModel): Double {
        if (model.safeBelly <= 0.0 || model.safeDepth <= 0.0) {
            return 0.0
        }
        val bellySquared = model.safeBelly * model.safeBelly
        return Math.PI / 6.0 * bellySquared * model.safeDepth
    }

    /** 兜底情形标签清单：按批次出现顺序去重，供注记罗列触发过哪几类兜底。 */
    fun fallbackLabels(models: List<FishCrackBlankModel>): List<String> {
        val labels = linkedSetOf<String>()
        for (model in models) {
            if (model.isFallback) {
                labels.add(model.category.label)
            }
        }
        return labels.toList()
    }

    /**
     * 批次内最严重兜底情形标签。
     *
     * 严重度取枚举 severity 最大值；无兜底返回“无”。
     * 为什么取最严重：复核时先看需要回查来源的重兜底，轻兜底可批量裁剪。
     */
    fun worstLabel(models: List<FishCrackBlankModel>): String {
        val worst = models.filter { it.isFallback }
            .maxByOrNull { it.category.severity }
        return worst?.category?.label ?: "无"
    }

    /** 把单条结果转成注记项。 */
    fun toItem(model: FishCrackBlankModel): FishCrackBlankStatItem {
        return FishCrackBlankStatItem(
            categoryLabel = model.category.label,
            isFallback = model.isFallback,
            safeCavityVolume = safeCavityVolume(model)
        )
    }

    /**
     * 安全腔体积档位：大腔 / 中腔 / 小腔。
     *
     * 阈值按立方毫米粗分：≥ 40000 大腔，≥ 10000 中腔，其余小腔。
     * 边界归属写死：恰等于阈值归偏低一档，避免把临界腔高估成大腔。
     * 非正体积返回“无腔”，不抛异常。
     */
    fun volumeBand(volume: Double): String {
        return when {
            volume <= 0.0 -> "无腔"
            volume >= 40000.0 -> "大腔"
            volume >= 10000.0 -> "中腔"
            else -> "小腔"
        }
    }

    /** 批次平均腔体积档位；空批次返回“无腔”。 */
    fun averageVolumeBand(models: List<FishCrackBlankModel>): String {
        val stats = summarize(models)
        return volumeBand(stats.averageSafeVolume)
    }

    /**
     * 批次汇总。
     *
     * 计数规则：兜底与正常分开记，类别按标签聚合；均分只对有体积的条目取平均，
     * 空批次返回 0。为什么不把零体积条目计入分母：零体积来自非正尺寸，
     * 计入会拉低均值且无工艺含义。
     */
    fun summarize(models: List<FishCrackBlankModel>): FishCrackBlankBatchStats {
        val fallback = models.count { it.isFallback }
        val normal = models.size - fallback
        val high = models.count { it.category.severity == 2 }
        val mild = models.count { it.category.severity == 1 }
        val counts = linkedMapOf<String, Int>()
        var volumeSum = 0.0
        var volumeCount = 0
        for (model in models) {
            val label = model.category.label
            counts[label] = (counts[label] ?: 0) + 1
            val volume = safeCavityVolume(model)
            if (volume > 0.0) {
                volumeSum += volume
                volumeCount += 1
            }
        }
        val average = if (volumeCount == 0) 0.0 else volumeSum / volumeCount
        return FishCrackBlankBatchStats(
            total = models.size,
            fallbackCount = fallback,
            normalCount = normal,
            highSeverityCount = high,
            mildSeverityCount = mild,
            categoryCounts = counts,
            averageSafeVolume = average
        )
    }
}
