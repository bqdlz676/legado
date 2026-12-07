package io.legado.app.core.host.whitenessweight

// 本包只做窑次双权重排序注记：按出灰率与耗煤两套权重给各窑次打分排序，
// 输出 TopK、逐条归一明细与贡献分解（出灰段占比、耗煤段占比）；两套方案可切。
// 纯 JVM 口径：无平台依赖、无随机、无系统钟。

/** 权重方案：均衡两套各半；出灰优先抬高出灰段权重、压低耗煤段权重。 */
enum class WeightScheme(
    val label: String,
    val yieldWeight: Double,
    val coalWeight: Double
) {
    /** 均衡：出灰与耗煤各占一半，适合常规窑次评比。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 出灰优先：出灰段七成、耗煤段三成，适合追求产能的窑期。 */
    YIELD_FIRST("出灰优先", 0.7, 0.3)
}

/** 分数档位：按原始分三段，便于快速标识窑次优劣。 */
enum class ScoreBand(val label: String) {
    /** 优：总分位于上三段。 */
    GOOD("优"),

    /** 中：总分位于中三段。 */
    MID("中"),

    /** 差：总分位于下三段。 */
    POOR("差")
}

/** 单条窑次记录：id 为窑次编号，yieldRate 为出灰率，coalTons 为耗煤吨数。 */
data class WhitenessWeightRecord(
    val id: String,
    val yieldRate: Double,
    val coalTons: Double
)

/** 排序条目：总分、百分制分、两段归一值与贡献占比一并落库，便于展示分解。 */
data class WhitenessWeightEntry(
    val rank: Int,
    val id: String,
    val yieldRate: Double,
    val coalTons: Double,
    val normalizedYield: Double,
    val normalizedCoal: Double,
    val score: Double,
    val score100: Double,
    val scoreBand: ScoreBand,
    val yieldShare: Double,
    val coalShare: Double
)

/** 批次汇总：记录样本规模与两段平均水平，作为排序结果的对照基线。 */
data class WhitenessWeightSummary(
    val batchSize: Int,
    val averageYield: Double,
    val averageCoal: Double,
    val bestYield: Double,
    val bestCoal: Double,
    val yieldCoalRatio: Double
)

/** 错误码：空批次、非法记录、非法 K 各自落确定码，不抛异常。 */
sealed class WhitenessWeightCode {
    /** 批次有效，排序成立。 */
    data object Ok : WhitenessWeightCode()

    /** 记录列表为空：没有可比对象，不产出排序。 */
    data object EmptyRecords : WhitenessWeightCode()

    /** 某条记录出灰率或耗煤为 NaN、负值：度量缺失，不能参与归一化。 */
    data object InvalidRecord : WhitenessWeightCode()

    /** TopK 的 K 小于 1：切片长度非法。 */
    data object InvalidK : WhitenessWeightCode()
}

/** 宿主状态机：空闲 → 已排序 / 失败态。 */
sealed class WhitenessWeightState {
    /** 尚未收到任何批次。 */
    data object Idle : WhitenessWeightState()

    /** 排序完成：携带方案、批次汇总与 TopK 条目。 */
    data class Ranked(
        val scheme: WeightScheme,
        val limit: Int,
        val summary: WhitenessWeightSummary,
        val entries: List<WhitenessWeightEntry>
    ) : WhitenessWeightState()

    /** 批次非法，携带错误码；原始记录不在此回显，避免状态对象过重。 */
    data class Failed(val code: WhitenessWeightCode) : WhitenessWeightState()
}

/** 宿主可接收的事件。 */
sealed class WhitenessWeightEvent {
    /** 提交批次与方案请求排序。 */
    data class Rank(
        val records: List<WhitenessWeightRecord>,
        val k: Int,
        val scheme: WeightScheme
    ) : WhitenessWeightEvent()

    /** 复位到空闲态并清空累计。 */
    data object Reset : WhitenessWeightEvent()
}

/** 排序常数：最小合法 K、浮点兜底阈值与百分制换算刻度。 */
object WhitenessWeightConst {
    /** K 的下限：至少取第一名。 */
    const val MIN_K: Int = 1

    /** 分数兜底阈值：原始分小于此值时，两段占比平权各半，避免 0/0。 */
    const val SCORE_EPSILON: Double = 1e-12

    /** 百分制刻度：原始分零到一映射到零到一百。 */
    const val PERCENTILE_SCALE: Double = 100.0

    /** 中档下限：原始分高于此值且低于优档线为中。 */
    const val BAND_MID: Double = 0.33

    /** 优档下限：原始分高于此值为优。 */
    const val BAND_GOOD: Double = 0.66
}
