package io.legado.app.core.host.limepitweight

// 双权重排序模块（limepitweight）：按成革率与工时两套权重给批次排序，
// 并逐条拆出成革段、工时段的贡献占比。只做作坊批次注记口径，不接采购报价。
// 分层：Model 承载方案、入参与排名结果；Host 做归一化、加权与排序；Stats 做汇总。

/** 权重方案：两套可切换；权重和恒为 1，保证分数可比。 */
enum class WeightScheme(
    val code: String,
    val label: String,
    val yieldWeight: Double,
    val laborWeight: Double,
    val description: String
) {
    BALANCED("W0", "均衡", 0.5, 0.5, "成革率与工时各占一半，适合常规批次对照。"),
    YIELD_FIRST("W1", "成革优先", 0.7, 0.3, "成革率占七成，工时占三成，适合优先看出革量的批次。");

    /** 权重和自检：恒为 1；新增方案时在此核对，避免分数被权重放大。 */
    val weightSum: Double get() = yieldWeight + laborWeight
}

/** 批次入参：编号、成革率（0–1）、工时（小时，越低越省工）。 */
data class WeightItem(
    val id: String,
    val yieldRatio: Double,
    val laborHours: Double
)

/** 排名结果：分数、两段贡献与占比全部落确定值；占比分母为零时按均分兜底。 */
data class WeightRank(
    val id: String,
    val rank: Int,
    val score: Double,
    val yieldContrib: Double,
    val laborContrib: Double,
    val yieldShare: Double,
    val laborShare: Double,
    val rawYield: Double,
    val rawHours: Double
)

/** 入参校验码；非法批次不进排名，带码留档。 */
enum class WeightCode {
    OK,               // 成革率与工时均可参与归一化
    YIELD_NAN,        // 成革率非有限数
    HOURS_NAN,        // 工时非有限数
    YIELD_NEGATIVE,   // 成革率为负，比例上不成立
    HOURS_NEGATIVE    // 工时为负，时序上不成立
}

/** 排序常数：占比兜底与编号空值处理集中在此。 */
object WeightConstants {
    // 占比分母为零时的兜底占比：两段各半，避免除零得到 NaN。
    const val SHARE_FALLBACK: Double = 0.5
    // 归一化平场兜底值：全批同值时归一化取中位 0.5，不偏置任何批次。
    const val NORM_FLAT: Double = 0.5
    // 成革率合法区间 0–1；工时合法下限 0，上限只做软参考不截断。
    const val YIELD_MIN: Double = 0.0
    const val YIELD_MAX: Double = 1.0
}

/** 纯函数归一化与加权工具；Host 与 Stats 共用同一口径。 */
object WeightMath {

    /** 成革率归一化：越高越好；max==min 时全场取中位 0.5，杜绝除零。 */
    fun normalizeYield(value: Double, min: Double, max: Double): Double {
        if (!value.isFinite()) return 0.0
        if (max <= min) return WeightConstants.NORM_FLAT
        val raw = (value - min) / (max - min)
        return raw.coerceIn(0.0, 1.0)
    }

    /** 工时归一化：越低越好；max==min 时全场取中位 0.5。 */
    fun normalizeLabor(value: Double, min: Double, max: Double): Double {
        if (!value.isFinite()) return 0.0
        if (max <= min) return WeightConstants.NORM_FLAT
        val raw = (max - value) / (max - min)
        return raw.coerceIn(0.0, 1.0)
    }

    /** 加权总分 = 成革段贡献 + 工时段贡献；权重来自方案，不在函数内另设。 */
    fun score(yieldNorm: Double, laborNorm: Double, scheme: WeightScheme): Double =
        scheme.yieldWeight * yieldNorm + scheme.laborWeight * laborNorm

    /** 成革段贡献：权重 × 归一化成革率。 */
    fun yieldContribution(yieldNorm: Double, scheme: WeightScheme): Double =
        scheme.yieldWeight * yieldNorm

    /** 工时段贡献：权重 × 归一化工时。 */
    fun laborContribution(laborNorm: Double, scheme: WeightScheme): Double =
        scheme.laborWeight * laborNorm

    /**
     * 占比分解：段贡献 / 总分；总分非正时两段各半兜底。
     * 为什么占比要单独算：排序看总分，复盘看结构，两段分开留档才看得清取舍。
     */
    fun shares(score: Double, yieldContrib: Double, laborContrib: Double): Pair<Double, Double> {
        if (!score.isFinite() || score <= 0.0) {
            return WeightConstants.SHARE_FALLBACK to WeightConstants.SHARE_FALLBACK
        }
        val yShare = (yieldContrib / score).coerceIn(0.0, 1.0)
        val lShare = (laborContrib / score).coerceIn(0.0, 1.0)
        return yShare to lShare
    }

    /** 入参校验：先 NaN 后负值；编号为空串由 Host 兜底补默认号。 */
    fun check(item: WeightItem): WeightCode {
        if (!item.yieldRatio.isFinite()) return WeightCode.YIELD_NAN
        if (!item.laborHours.isFinite()) return WeightCode.HOURS_NAN
        if (item.yieldRatio < WeightConstants.YIELD_MIN) return WeightCode.YIELD_NEGATIVE
        if (item.laborHours < 0.0) return WeightCode.HOURS_NEGATIVE
        return WeightCode.OK
    }
}
