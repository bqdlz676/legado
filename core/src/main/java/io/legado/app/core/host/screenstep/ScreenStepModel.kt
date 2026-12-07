package io.legado.app.core.host.screenstep

// 遮蔽阶口径：把透光率切五档（全透/半透/微遮/重遮/不透），给出阶区间与落阶判定，
// 供室内界面按档注记。本包纯 JVM，不依赖平台类型、时钟与随机源。

/**
 * 落阶错误码。
 * 为什么用错误码而不是抛异常：界面链路要对脏值做确定性降级，
 * NaN 与越界值都返回 Failed 状态，由调用方按码展示保底档。
 */
enum class ScreenStepErr {
    // 入参合法，落阶完成
    OK,
    // 透光率为 NaN / 无穷：脏值不可参与区间比较
    TRANSPARENCY_NAN,
    // 透光率落在 [0,1] 之外：口径上透光率不可能为负或大于 1
    OUT_OF_RANGE
}

/**
 * 遮蔽五阶。
 * 区间按透光率 t 左闭右开：[low, high)，最顶阶含上界 1.0。
 * 等值归属写死：边界值归低阶（遮蔽更轻、透光更高的一档），
 * 例如 t=0.08 归重遮、t=0.30 归微遮、t=0.55 归半透、t=0.80 归全透；
 * 为什么偏宽松归属：注记口径宁轻勿重，边界值不重复计入相邻两档。
 */
enum class ScreenStepRank(
    // 界面展示名
    val label: String,
    // 区间下界（含）
    val low: Double,
    // 区间上界（不含，全透阶除外）
    val high: Double
) {
    // 不透：t ∈ [0.00, 0.08)
    OPAQUE("不透", 0.00, 0.08),
    // 重遮：t ∈ [0.08, 0.30)
    HEAVY("重遮", 0.08, 0.30),
    // 微遮：t ∈ [0.30, 0.55)
    SLIGHT("微遮", 0.30, 0.55),
    // 半透：t ∈ [0.55, 0.80)
    SEMI("半透", 0.55, 0.80),
    // 全透：t ∈ [0.80, 1.00]
    TRANSPARENT("全透", 0.80, 1.00);

    companion object {
        // 从轻到重的顺序表：排序、相邻阶查找都按此顺序，避免散落数组
        val LIGHT_TO_HEAVY: List<ScreenStepRank> =
            listOf(TRANSPARENT, SEMI, SLIGHT, HEAVY, OPAQUE)
    }
}

/** 落阶规格：只承载透光率一个输入，口径单一，便于幂等复算。 */
data class ScreenStepSpec(
    // 待落阶的透光率，口径 0..1
    val transparency: Double
)

/**
 * 落阶结果。
 * 除档位外保留区间端点与错误码，界面注记可直接回显落在哪一档的哪一段。
 */
data class ScreenStepResult(
    // 命中的遮蔽阶
    val rank: ScreenStepRank,
    // 本阶区间下界（含）
    val bandLow: Double,
    // 本阶区间上界（不含）
    val bandHigh: Double,
    // 输入透光率原值
    val transparency: Double,
    // 错误码；OK 表示档位可用
    val err: ScreenStepErr
)

/**
 * 宿主状态机。
 * sealed 限定三态，界面分支不漏态；状态只承载规格与结果，不持有副作用。
 */
sealed class ScreenStepState {
    // 待输入
    data object Idle : ScreenStepState()

    // 已落阶
    data class Ranked(
        val spec: ScreenStepSpec,
        val result: ScreenStepResult
    ) : ScreenStepState()

    // 入参非法
    data class Failed(
        val spec: ScreenStepSpec,
        val err: ScreenStepErr
    ) : ScreenStepState()
}

/** 宿主动作：触发落阶 / 复位。 */
sealed class ScreenStepAction {
    // 给定透光率触发落阶
    data class Classify(val spec: ScreenStepSpec) : ScreenStepAction()

    // 复位回空态
    data object Reset : ScreenStepAction()
}

/** 口径常量：区间边界集中处，改档位阈值只动本对象。 */
object ScreenStepConstants {
    // 透光率合法下界（含）
    const val MIN_TRANSPARENCY: Double = 0.00

    // 透光率合法上界（含）
    const val MAX_TRANSPARENCY: Double = 1.00
}
