package io.legado.app.core.tagboard.heat

/**
 * 热度三档：冷 / 温 / 热。阈值由 [HeatDegrader] 入参可调，档位枚举本身不含魔法数。
 *
 * 〔次序〕[HeatDegrader] 出榜按热 → 温 → 冷排列；枚举顺序与出榜次序一致，便于对照。
 */
enum class HeatTier {
    /** 冷档：计数低于温档阈值，或无数据（≤0）。 */
    COLD,

    /** 温档：计数达到温档阈值、未达热档阈值。 */
    WARM,

    /** 热档：计数达到热档阈值。 */
    HOT,
}

/**
 * 一条定级结论：标签归到档位后随榜回传；计数为合并同标签后的最大值。
 *
 * @param tag 归一后标签名
 * @param count 定级所用计数（同标签重复出现取最大值）
 * @param tier 所属热度档
 * @param originalIndex 首见原始下标；同标签重复合并时保留首条下标，供并列兜底回源
 */
data class HeatRank(
    val tag: String,
    val count: Int,
    val tier: HeatTier,
    val originalIndex: Int,
)

/**
 * 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是哪一条脏数据被跳过。
 *
 * 〔DUP 说明〕简单名 `BlankDropped` 在 tree / column / heat 三包内各自声明，靠 FQN
 * 隔离，包间互不 import；详见批单 §DUP。
 */
data class BlankDropped(
    val originalIndex: Int,
    val rawTag: String?,
)

/**
 * 定级留痕汇总：空白剔除、零值归冷、并列计数、同标签合并逐条可回源；成功态必带本对象，
 * 字段为 0 或空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 tree / column / heat 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；详见批单 §DUP。
 */
data class Trace(
    /** 折叠后为空白、未占位的原始条目清单。 */
    val droppedBlanks: List<BlankDropped>,

    /** 计数 ≤0、按无数据归冷档的条数。 */
    val zeroCount: Int,

    /** 与其他条目计数相同、触发标签字典序兜底的条目条数。 */
    val tieCount: Int,

    /** 同标签重复出现、被合并取最大值的多余条目条数。 */
    val mergedDuplicateCount: Int,
)

/**
 * 定级结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface HeatOutcome {

    /**
     * 成榜态：存活条目定级完成。[ranks] 按热 → 温 → 冷排列，档内按标签字典序升序、
     * 并列按首见下标升序；[tiers] 为同次序的分档视图，便于上层按档渲染。
     */
    data class Ranked(
        val ranks: List<HeatRank>,
        val tiers: Map<HeatTier, List<HeatRank>>,
        val trace: Trace,
    ) : HeatOutcome

    /**
     * 空态：入参序列为空，或剔除空白后无任何存活条目。带原因与空白留痕交上层提示，
     * 不返回空榜让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : HeatOutcome
}
