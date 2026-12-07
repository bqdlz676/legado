package io.legado.app.core.host.latticeweight

// 窗位双权重口径：按遮蔽比与用材等级两段打分，输出 TopK 排序与逐条贡献分解，
// 两套权重方案（均衡 / 遮蔽优先）可切换。本包纯 JVM，无平台依赖。

/**
 * 排序错误码。
 * 为什么用错误码：空列表、全非法等边界都返回确定报告对象，不抛异常；
 * 调用方按错误码决定展示空态还是榜单。
 */
enum class LatticeWeightErr {
    // 至少有一个合法候选，榜单可用
    OK,
    // 候选列表为空：没有可排序对象
    EMPTY_CANDIDATES,
    // 候选全部非法：无有效条目可入榜
    NO_VALID
}

/**
 * 权重方案。
 * 两段权重之和恒为 1；新增方案只在枚举里加一行，宿主打分公式不变。
 */
enum class LatticeWeightScheme(
    // 方案展示名
    val label: String,
    // 遮蔽段权重
    val occlusionWeight: Double,
    // 用材段权重
    val materialWeight: Double
) {
    // 均衡：遮蔽与用材各占一半，适合常规选位
    BALANCED("均衡", 0.50, 0.50),
    // 遮蔽优先：遮蔽段占七成，适合优先挡光的场景
    OCCLUSION_FIRST("遮蔽优先", 0.70, 0.30);

    /** 权重和自检：恒为 1，口径改动时由测试守住。 */
    fun weightSum(): Double = occlusionWeight + materialWeight
}

/**
 * 窗位候选。
 * occlusion 为遮蔽比 0..1；materialGrade 为用材等级 1..5，越高越好。
 * id 仅作标识与同分排序兜底，不参与打分。
 */
data class LatticeWeightCandidate(
    // 候选标识
    val id: String,
    // 遮蔽比 0..1
    val occlusion: Double,
    // 用材等级 1..5
    val materialGrade: Int
)

/**
 * 逐条贡献分解。
 * 原始分两段各自归一到 0..1，再按方案权重加权；份额为加权段占总分比例，
 * 便于界面展示“遮蔽段 / 用材段各占多少”。
 */
data class LatticeWeightBreakdown(
    // 遮蔽原始分（= 遮蔽比）
    val occlusionScore: Double,
    // 用材原始分（等级归一到 0..1）
    val materialScore: Double,
    // 加权后遮蔽段贡献
    val weightedOcclusion: Double,
    // 加权后用材段贡献
    val weightedMaterial: Double,
    // 遮蔽段占总分比例 0..1
    val occlusionShare: Double,
    // 用材段占总分比例 0..1
    val materialShare: Double,
    // 加权总分 0..1
    val total: Double
)

/** 榜单条目：名次从 1 起，附带总分、分解与所用方案。 */
data class LatticeWeightEntry(
    // 候选标识
    val candidateId: String,
    // 名次（1 起）
    val rank: Int,
    // 加权总分
    val total: Double,
    // 贡献分解
    val breakdown: LatticeWeightBreakdown,
    // 打分所用方案名
    val schemeLabel: String
)

/** 排序报告：榜单条目、方案、请求的 TopK 与合法/非法计数。 */
data class LatticeWeightReport(
    // 入榜条目（已按总分降序）
    val entries: List<LatticeWeightEntry>,
    // 所用权重方案
    val scheme: LatticeWeightScheme,
    // 请求的 TopK（原样保留，便于界面核对截断口径）
    val requestedTopK: Int,
    // 合法候选数
    val validCount: Int,
    // 非法候选数
    val invalidCount: Int,
    // 错误码
    val err: LatticeWeightErr
)

/** 宿主状态机：待输入 / 已出榜单 / 失败。 */
sealed class LatticeWeightState {
    // 待输入
    data object Idle : LatticeWeightState()

    // 已出榜单
    data class Ranked(val report: LatticeWeightReport) : LatticeWeightState()

    // 失败（空列表或全非法）
    data class Failed(val err: LatticeWeightErr) : LatticeWeightState()
}

/** 宿主动作：提交候选排序 / 复位。 */
sealed class LatticeWeightAction {
    // 给定候选、方案与 TopK 触发排序
    data class Rank(
        val candidates: List<LatticeWeightCandidate>,
        val scheme: LatticeWeightScheme,
        val topK: Int
    ) : LatticeWeightAction()

    // 复位回空态
    data object Reset : LatticeWeightAction()
}

/** 口径常量：用材等级区间与打分边界集中处。 */
object LatticeWeightConstants {
    // 用材等级下限
    const val GRADE_MIN: Int = 1

    // 用材等级上限
    const val GRADE_MAX: Int = 5

    // 遮蔽比合法下界
    const val OCCLUSION_MIN: Double = 0.0

    // 遮蔽比合法上界
    const val OCCLUSION_MAX: Double = 1.0
}
