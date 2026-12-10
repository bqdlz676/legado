package io.legado.app.core.host.pulleyweight

/**
 * 双权重排序域模型：按出水量与耗力两路加权给井位排序，出 TopK 与贡献分解。
 * 纯 JVM 计算件：不读系统钟、不做 IO；权重口径由枚举切换。
 */

/**
 * 排序候选项。
 *
 * @param id 稳定标识，用于同分排序与结果回查；不参与归一化
 * @param outputL 出水量（升），越高越好，须为非负有限值
 * @param effort 耗力指数（0 到 1 量级），越低越好；可为任意非负有限值，批内归一
 */
data class PulleyweightItem(
    val id: String,
    val outputL: Double,
    val effort: Double
)

/**
 * 两套权重口径。
 * OutputFirst 重出水量 7:3；EffortFirst 重省力 3:7。
 * 权重和为 1，使总分落在两路归一后的同一量纲上，可跨口径比较。
 */
enum class PulleyweightMode(val outputWeight: Double, val effortWeight: Double) {
    /** 出水量优先：取水多的井位靠前 */
    OutputFirst(0.7, 0.3),

    /** 省力优先：耗力低的井位靠前 */
    EffortFirst(0.3, 0.7)
}

/**
 * 贡献路别：出水量路与省力路，用于标注 TopK 由哪一路主导。
 */
enum class PulleyweightRoute {
    /** 出水量路主导 */
    Output,

    /** 省力路主导 */
    Effort
}

/**
 * 取用档位：按总分划优先取用、可用、暂缓三档。
 * 档位阈值写死在宿主，供上层直接按档派工，不必重复解析总分。
 */
enum class PulleyweightBand {
    /** 优先取用：总分高，两路表现都靠前 */
    Prefer,

    /** 可用：总分居中，按需安排 */
    Usable,

    /** 暂缓：总分偏低，先观察或改造 */
    Hold
}

/**
 * 排序入参。
 *
 * @param items 候选井位列表；空批次落 Empty 态
 * @param topK 取回前 K 项；非正归 TopKInvalid
 * @param mode 权重口径，两套可切
 */
data class PulleyweightSpec(
    val items: List<PulleyweightItem>,
    val topK: Int,
    val mode: PulleyweightMode
)

/**
 * 归因码：空批、K 非法、单项非法、NaN 分栏，便于定位脏数据来自哪一层。
 */
enum class PulleyweightCode {
    /** 排序成立 */
    Ok,

    /** 候选列表为空 */
    EmptyBatch,

    /** topK 非正 */
    TopKInvalid,

    /** 单项出水量或耗力为负 */
    ItemInvalid,

    /** 入参含 NaN 或无穷 */
    NaNInput
}

/**
 * 单项排序记录：总分与两路贡献分解落账，可审计权重各起多大作用。
 *
 * @param id 候选项标识
 * @param score 加权总分 = 出水量贡献 + 省力贡献
 * @param outputContribution 出水量路贡献 = 出水量权重 × 出水量归一
 * @param effortContribution 省力路贡献 = 省力权重 × 省力优势归一
 * @param outputNorm 出水量批内 min-max 归一值
 * @param effortAdvantageNorm 省力优势归一（耗力越低越接近 1）
 * @param outputShare 出水量路贡献占总分比例；总分近零时落 0.5 平分
 * @param effortShare 省力路贡献占总分比例；与 outputShare 互补
 * @param band 取用档位
 * @param rank 排序位次，从 1 起
 */
data class PulleyweightRanked(
    val id: String,
    val score: Double,
    val outputContribution: Double,
    val effortContribution: Double,
    val outputNorm: Double,
    val effortAdvantageNorm: Double,
    val outputShare: Double,
    val effortShare: Double,
    val band: PulleyweightBand,
    val rank: Int
)

/**
 * 排序结果：top 为截断后的 TopK，all 为全量有序表，便于上层回放完整顺序。
 *
 * @param top 截断后的前 K 项
 * @param all 全量有序表
 * @param mode 本次使用的权重口径
 * @param averageScore 全量总分均值，供判断本批整体水位
 * @param preferCount 优先取用档数量
 * @param usableCount 可用档数量
 * @param holdCount 暂缓档数量
 * @param topOutContribution TopK 出水量路贡献合计
 * @param topEffortContribution TopK 省力路贡献合计
 * @param routeLead TopK 合计贡献更高的主导路别
 */
data class PulleyweightResult(
    val top: List<PulleyweightRanked>,
    val all: List<PulleyweightRanked>,
    val mode: PulleyweightMode,
    val averageScore: Double,
    val preferCount: Int,
    val usableCount: Int,
    val holdCount: Int,
    val topOutContribution: Double,
    val topEffortContribution: Double,
    val routeLead: PulleyweightRoute
)

/**
 * 宿主状态：Empty 对应空批次，Ready 出排序，Failed 带码，Degraded 占位对齐。
 */
sealed interface PulleyweightState {

    /** 无候选可排 */
    data object Empty : PulleyweightState

    /** 排序成功态 */
    data class Ready(val result: PulleyweightResult, val code: PulleyweightCode) : PulleyweightState

    /** 校验失败态 */
    data class Failed(val code: PulleyweightCode, val reason: String) : PulleyweightState

    /** 降级占位：本域无降级路径 */
    data object Degraded : PulleyweightState
}
