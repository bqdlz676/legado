package io.legado.app.core.host.gritgradestep

/**
 * 磨刃分阶包的数据模型（gritgradestep）。
 * 为什么把阶位枚举与边界常量放在模型层：分阶判定是查表式纯逻辑，
 * 边界值归属写死后不得在 Host 里临时改口径，保证同一块磨石永远落同一阶。
 */

// 去皮与粗磨分界（目）：低于此目数视为去皮整形，不进入常规磨刃序列。
const val STEP_BOUND_PEEL = 60.0

// 粗磨与中磨分界（目）：边界 220 归粗磨（较粗一阶），见 Host 归属注释。
const val STEP_BOUND_COARSE = 220.0

// 中磨与细磨分界（目）：边界 600 归中磨。
const val STEP_BOUND_MEDIUM = 600.0

// 细磨与荡刀分界（目）：边界 1500 归细磨。
const val STEP_BOUND_FINE = 1500.0

// 荡刀上界（目）：边界 3000 归荡刀；高于此目数超出本包五阶口径。
const val STEP_BOUND_STROP = 3000.0

// 合法目数下限：低于此值颗粒粗到无法受控切削，判无效而不是归入去皮。
const val STEP_GRIT_MIN = 40.0

// 合法目数上限：高于此值已属抛光材料，不在磨刃五阶内。
const val STEP_GRIT_MAX = 5000.0

/**
 * 磨刃五阶加无效档。
 * order 从粗到细编号：去皮 0 … 荡刀 4；INVALID 为 -1，不参与阶序推进。
 */
enum class StepTier(val label: String, val order: Int) {
    // 去皮：极低目数，去氧化皮与大缺口整形。
    PEEL("去皮", 0),
    // 粗磨：建立刃口基本几何，切削量大。
    COARSE("粗磨", 1),
    // 中磨：消除粗磨划痕，过渡到细磨。
    MEDIUM("中磨", 2),
    // 细磨：细化刃口，为荡刀留均匀基面。
    FINE("细磨", 3),
    // 荡刀：去除毛刺、收敛刃口，不磨去大料。
    STROP("荡刀", 4),
    // 无效档：脏值或越界值落点，序列推进时自动跳过。
    INVALID("无效", -1)
}

/**
 * 单次分阶结果。
 * boundaryHit 标记是否恰好落在四条分界目数上，便于测试锁定归属口径；
 * note 记录判定理由，无效档注明越界方向。
 */
data class StepResult(
    val tier: StepTier,
    val grit: Double,
    val boundaryHit: Boolean,
    val note: String
)

/**
 * 一批分阶结果的计数表。
 * counts 覆盖全部六档（含 INVALID），空表各档为 0，保证上层遍历不缺档。
 */
data class StepTally(
    val counts: Map<StepTier, Int>,
    val total: Int
)

// 去皮阶单次允许磨去量（毫米）：整形去皮，允许量大但不碰刃口几何。
const val ALLOWANCE_PEEL_MM = 0.2

// 粗磨阶单次允许磨去量（毫米）：建立几何，去料量次之。
const val ALLOWANCE_COARSE_MM = 0.08

// 中磨阶单次允许磨去量（毫米）：消划痕，去料量小。
const val ALLOWANCE_MEDIUM_MM = 0.03

// 细磨阶单次允许磨去量（毫米）：细化基面，去料量很小。
const val ALLOWANCE_FINE_MM = 0.01

// 荡刀阶单次允许磨去量（毫米）：只去毛刺与卷边，几乎不去大料。
const val ALLOWANCE_STROP_MM = 0.002

/**
 * 相邻阶跳转记录。
 * jumped 为 true 表示两阶之间跳过了中间档，需要回炉补阶。
 */
data class StepTransition(
    val from: StepTier,
    val to: StepTier,
    val jumped: Boolean
)

/**
 * 阶序计划：应走阶段、缺阶清单与连续性结论。
 * 适用条件：上层按目标阶排工序时整包读取，不拆散字段再拼。
 */
data class StepPlan(
    val stages: List<StepTier>,
    val missing: List<StepTier>,
    val continuous: Boolean
)

// 去皮阶参考目数：登记缺目数时按此档基准提示。
const val REFERENCE_GRIT_PEEL = 50.0

// 粗磨阶参考目数：粗磨常用 120 目。
const val REFERENCE_GRIT_COARSE = 120.0

// 中磨阶参考目数：中磨常用 400 目。
const val REFERENCE_GRIT_MEDIUM = 400.0

// 细磨阶参考目数：细磨常用 1000 目。
const val REFERENCE_GRIT_FINE = 1000.0

// 荡刀阶参考目数：荡刀常用 2000 目。
const val REFERENCE_GRIT_STROP = 2000.0

/**
 * 档位档案：标签、目数区间与单次去料量一次打包。
 * 适用条件：工序表展示整档信息时读取，不再分别调 Host 多个方法。
 */
data class TierInfo(
    val tier: StepTier,
    val label: String,
    val lower: Double,
    val upper: Double,
    val allowanceMm: Double
)
