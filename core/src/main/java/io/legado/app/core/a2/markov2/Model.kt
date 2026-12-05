package io.legado.app.core.a2.markov2

/**
 * markov2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「单 token 无转移、未见状态、加 k 越界」这类兜底路径。
 */
enum class MarkovMark2 {
    /** 正常计数与归一，无兜底痕迹。 */
    PLAIN,

    /** 推定态：序列不足两个 token 没有可统计转移；或某状态出度为 0，概率行按占位推定。 */
    ASSUMED,

    /** 钳制态：加 k 平滑系数越出允许区间，夹回端点后再归一。 */
    CLAMPED,

    /** 非法输入态：空序列、查询词表外状态；结果不进正式统计口径。 */
    INVALID,
}

/** 平滑口径：NONE 不加平滑；LAPLACE 加一；ADD_K 加自定义 k。 */
enum class MarkovSmooth2 { NONE, LAPLACE, ADD_K }

/**
 * 单条转移回执。
 *
 * @param from 源状态
 * @param to 目标状态
 * @param count 实测转移次数；平滑未改计数口径
 * @param probability 归一后转移概率；词表外查询回 0.0
 * @param mark 三态标记
 */
data class TransitionCell2(
    val from: String,
    val to: String,
    val count: Long,
    val probability: Double,
    val mark: MarkovMark2,
)

/**
 * 某状态的整行转移回执。
 *
 * @param state 源状态
 * @param outgoing 实测出度总次数
 * @param cells 按词表顺序展开的转移格；未见目标也占位展开，便于逐格对账
 * @param rowProbabilitySum 本行概率之和（容差内应归 1）
 * @param mark 三态标记
 */
data class MarkovRow2(
    val state: String,
    val outgoing: Long,
    val cells: List<TransitionCell2>,
    val rowProbabilitySum: Double,
    val mark: MarkovMark2,
)

/**
 * 链合法性校验回执。
 *
 * @param valid 是否通过合法性校验
 * @param stateCount 词表状态数
 * @param edgeCount 实测有向转移边数（count>0 的 from-to 对）
 * @param reasons 不通过 / 需提示的条目，逐条可读；空表表示无提示
 */
data class ChainLegality2(
    val valid: Boolean,
    val stateCount: Int,
    val edgeCount: Int,
    val reasons: List<String>,
)
