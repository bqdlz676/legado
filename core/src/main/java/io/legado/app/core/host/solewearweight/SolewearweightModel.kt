package io.legado.app.core.host.solewearweight

/**
 * 双权重排序模块（solewearweight）：按耐穿指数与工时两套口径加权，输出 TopK 与贡献分解。
 * 为什么双权重：耐穿决定鞋品寿命，工时决定交付成本；单看任一维度都会把高耗工耐穿鞋或省工不耐穿鞋误排上前。
 * 适用条件：耐穿指数 0–100 越高越好，工时为非负小时数越低越好；非法值在 Host 兜底处理。
 */

/**
 * 待排鞋品条目。
 * 为什么工时用 Double：排产工时常含半小时估读，整数会丢粒度。
 * 适用条件：id 为业务侧可读标识；label 为工艺单名称。
 */
data class SolewearweightItem(
    val id: String,
    val label: String,
    val durability: Double,
    val workHours: Double
)

/**
 * 权重方案：两套可切换，权重和恒为 1。
 * 为什么权重写死在枚举：调权重属于口径变更，不允许调用方临时传裸比例，避免同批次口径不一致。
 * 适用条件：均衡方案五五开；耐穿优先方案把七成压在耐穿、三成留给工时。
 */
enum class WeightScheme(val code: String, val wDurability: Double, val wWork: Double, val label: String) {
    /** 均衡方案：耐穿与工时各占一半，用于日常排产参考。 */
    BALANCED("BAL", 0.5, 0.5, "均衡"),

    /** 耐穿优先：耐穿七成、工时三成，用于挑耐穿主力鞋款。 */
    DURABILITY_FIRST("DUR", 0.7, 0.3, "耐穿优先")
}

/**
 * 单条排序结果：含归一化得分、综合分与两段贡献占比。
 * 为什么占比单独存：下游要逐条复核综合分由哪一段撑起来，不能只给一个总分。
 */
data class RankEntry(
    val rank: Int,
    val item: SolewearweightItem,
    val durabilityScore: Double,
    val workScore: Double,
    val composite: Double,
    val durabilityShare: Double,
    val workShare: Double
)

/** 排序批次结果：空批次也返回确定对象，entries 为空列表而非 null。 */
data class RankResult(
    val ok: Boolean,
    val scheme: WeightScheme,
    val requestedK: Int,
    val entries: List<RankEntry>,
    val note: String
)

/**
 * 权重复核报告：汇总榜首、均分、均衡指数与第一梯队条数。
 * 为什么单列报告：排序结果供排产，复核报告供选型复盘，两类读法分开。
 */
data class WeightBalanceReport(
    val schemeLabel: String,
    val topId: String,
    val averageComposite: Double,
    val balanceIndex: Double,
    val aboveAverageCount: Int
)

/** 排序相关常量。 */
object SolewearweightBounds {
    /** 耐穿指数满分上限。 */
    const val DURABILITY_MAX = 100.0

    /** 归一化满分：工时最优条目得分锚点。 */
    const val SCORE_FULL = 100.0

    /** 归一化零分：工时最差条目得分锚点。 */
    const val SCORE_ZERO = 0.0
}
