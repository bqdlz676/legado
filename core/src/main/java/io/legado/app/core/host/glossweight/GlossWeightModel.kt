package io.legado.app.core.host.glossweight

/**
 * 墨次双权重排序数据模型。
 *
 * 两个原始量纲：
 * - [gloss] 墨色浓度（0–100）：越高越好，色泽黑润为优；
 * - [soot] 耗烟量（g）：越低越省烟，耗烟少为优。
 * 适用条件：本模型只承载原始量，归一化与加权在 Host 完成；
 * 排序结果供工序注记与选锭参考，不直接驱动排版渲染。
 */
data class GlossEntry(
    /** 墨锭批次编号，排序结果回传时用它回溯条目 */
    val id: String,
    /** 墨色浓度（0–100），越高越好 */
    val gloss: Double,
    /** 耗烟量（g），越低越好 */
    val soot: Double
) {

    /** 两个量纲是否均为有限数；脏值由 Host 入口统一清洗 */
    fun isFinite(): Boolean = gloss.isFinite() && soot.isFinite()

    /** 墨色是否落在 0–100 注记区间；越界值仍可参与排序，仅作标注 */
    fun glossInRange(): Boolean = gloss in 0.0..100.0

    /** 耗烟量是否非负；负烟量属录入笔误，Host 清洗时按 0 兜底 */
    fun sootNonNegative(): Boolean = soot >= 0.0

    /** 一行紧凑标签：编号加注两个原始量，便于台账留痕 */
    fun compactLabel(): String = "$id·色${gloss}·烟${soot}g"
}

/**
 * 两套可切权重方案。
 * [glossWeight] 作用于归一化墨色，[sootWeight] 作用于归一化省烟度；
 * 两权重之和约定为 1.0，便于把贡献占比解释为“得分来自哪一段”。
 */
enum class WeightScheme(
    /** 方案中文名，用于注记与界面文案 */
    val label: String,
    /** 墨色段权重 */
    val glossWeight: Double,
    /** 省烟段权重 */
    val sootWeight: Double
) {
    /** 均衡方案：色泽与省烟各占一半 */
    BALANCED("均衡", 0.5, 0.5),

    /** 省烟优先方案：压低耗烟权重占比，色泽仅作次要参考 */
    SOOT_SAVING("省烟优先", 0.3, 0.7);

    /** 权重是否归一：两段之和应等于 1.0，供自检调用 */
    fun isNormalized(): Double = glossWeight + sootWeight
}

/**
 * 得分档位：按加权总分把条目归入优、中、差三档。
 * 阈值只作注记分档，不改变排序次序。
 */
enum class ScoreBand(
    /** 档位中文名 */
    val label: String
) {
    /** 优：总分高，色泽与省烟俱佳 */
    EXCELLENT("优"),

    /** 中：总分居中，有一项偏弱 */
    FAIR("中"),

    /** 差：总分偏低，需复查原料或工序 */
    POOR("差")
}

/**
 * 排序后的单条结果：携带总分与逐条贡献分解。
 * [glossShare] 与 [sootShare] 为两段贡献占比，和为 1.0；
 * [rank] 从 1 开始，便于台账直接展示名次。
 */
data class RankedEntry(
    /** 原始条目 */
    val entry: GlossEntry,
    /** 加权总分（0–1 区间归一后加权） */
    val score: Double,
    /** 墨色段加权得分 */
    val glossPart: Double,
    /** 省烟段加权得分 */
    val sootPart: Double,
    /** 墨色段贡献占比 */
    val glossShare: Double,
    /** 省烟段贡献占比 */
    val sootShare: Double,
    /** 名次，从 1 起 */
    val rank: Int
) {
    /** 是否为榜首；名次 1 为最优，供台账高亮使用 */
    fun isTopRank(): Boolean = rank == 1
}

/**
 * 一批排序结果的封装。
 * [topK] 为实际截取值；空批时 [entries] 为空列表，字段均不为 null。
 */
data class RankResult(
    /** 生效的权重方案 */
    val scheme: WeightScheme,
    /** 排序并截断后的条目，名次从 1 起 */
    val entries: List<RankedEntry>,
    /** 实际使用的 TopK 值（已按列表长度收敛） */
    val topK: Int
)

/**
 * 排序查询参数：方案与取前几名绑定在一起传递。
 * 为什么封装成对象：调用方常同时改方案与 K，分开传参容易出现两者不一致。
 */
data class RankQuery(
    /** 权重方案 */
    val scheme: WeightScheme,
    /** 取前几名；负值按 0 处理，超长按全长收敛 */
    val topK: Int
) {
    /** K 是否为非负；负值在排序时按 0 收敛，不算合法入参 */
    fun isKNonNegative(): Boolean = topK >= 0
}
