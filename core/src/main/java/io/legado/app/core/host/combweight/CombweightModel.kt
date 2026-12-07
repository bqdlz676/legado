package io.legado.app.core.host.combweight

/**
 * 妆品双权重排序包（combweight）：按用量与频次两路归一化后加权排序，纯计算、不碰 IO。
 * 口径：用量、频次各自在本批内做 min-max 归一化，再按所选口径加权求和；
 * 两套权重可切，排序结果带贡献分解，便于回看分数由哪一路撑起。
 */

/** 处理三态：Empty 未喂入；Ready 排序成立；Failed 归因到非法入参。 */
enum class CombweightStage {
    Empty,
    Ready,
    Failed
}

/** 归因错误码：非法入参返码不抛，上层按码兜底。 */
enum class CombweightCode {
    Ok,
    EmptyInput,
    InvalidUsage,
    InvalidFreq,
    InvalidTopK,
    NonFinite
}

/**
 * 两套权重口径：用量优先 7:3，频次优先 3:7。
 * 权重写死在枚举上，调用方只切口径名，不能临时传小数，避免同批两套分数不可比。
 */
enum class CombScheme(val usageWeight: Double, val freqWeight: Double) {
    UsageFirst(0.7, 0.3),
    FreqFirst(0.3, 0.7)
}

/** 一条待排序妆品：id 稳定标识，usage 用量、frequency 频次为原始计量值。 */
data class CombweightEntry(
    val id: String,
    val usage: Double,
    val frequency: Double
)

/**
 * 排序后的单条结果。
 * @param usageContrib 用量路加权贡献 = 用量权重 × 归一化用量
 * @param freqContrib 频次路加权贡献 = 频次权重 × 归一化频次
 * @param score 总分 = 两路贡献之和
 */
data class CombweightItem(
    val id: String,
    val usage: Double,
    val frequency: Double,
    val normUsage: Double,
    val normFreq: Double,
    val usageContrib: Double,
    val freqContrib: Double,
    val score: Double,
    val rank: Int
)

/**
 * 一批排序的不可变结果。
 * @param items 全量排序结果（已按分降序、同分 id 升序）
 * @param topItems 截到 TopK 的前若干条
 * @param usageShare 全批用量路贡献占比，频次路占比为 1 - usageShare
 */
data class CombweightModel(
    val stage: CombweightStage,
    val code: CombweightCode,
    val scheme: CombScheme,
    val topK: Int,
    val items: List<CombweightItem>,
    val topItems: List<CombweightItem>,
    val usageShare: Double,
    val message: String
) {
    companion object {
        /** 空态占位：列表空、占比零，供无数据时直接持有，不出 null。 */
        val Empty = CombweightModel(
            stage = CombweightStage.Empty,
            code = CombweightCode.Ok,
            scheme = CombScheme.UsageFirst,
            topK = 0,
            items = emptyList(),
            topItems = emptyList(),
            usageShare = 0.0,
            message = "empty"
        )
    }
}
