package io.legado.app.core.host.rollcrushstep

// 本包只做药碾工艺注记：碾粉分阶与粉末细度落档，不涉及医方配伍与药圃收储。

/** 碾粉五阶：按工序推进顺序排列，注释说明每阶的进入条件。 */
enum class MillStage {
    CLEAN,   // 净槽：上一批残渣未清，本批尚未入槽
    LOAD,    // 投料：槽已净，药材已铺入但未开碾
    COARSE,  // 粗碾：已开碾，尚未达到粗碾出料标准
    FINE,    // 细碾：粗碾完成，正在碾至细粉档
    SIFT     // 过筛：细碾完成，待筛分收粉
}

/** 四档粉末细度：按目数由低到高排列，目数越大粉越细。 */
enum class PowderGrade {
    COARSE,      // 粗粉：40 目以下
    MEDIUM,      // 中粉：40 目至 80 目以下
    FINE,        // 细粉：80 目至 120 目以下
    ULTRA_FINE   // 极细粉：120 目及以上
}

/**
 * 分阶输入：meshCount 为当前粉体目数；四个布尔位记录工序推进状态。
 * 布尔位按工序顺序读取，前一步未完成时不允许跳到后一步的阶位判定。
 */
data class RollcrushstepInput(
    val meshCount: Double,
    val cleaned: Boolean,
    val loaded: Boolean,
    val coarseDone: Boolean,
    val fineDone: Boolean
)

/** 落档结果：stage 为工序阶位，grade 为细度档，上下界回写便于注记表复核边界归属。 */
data class RollcrushstepResult(
    val stage: MillStage,
    val grade: PowderGrade,
    val lowerMesh: Double,
    val upperMesh: Double,
    val boundaryNote: String
)

/** 工序进度载体：stageIndex 为五阶顺序下标（0 起），progressRatio 为到过筛前的推进比例。 */
data class StageProgress(
    val stage: MillStage,
    val stageIndex: Int,
    val progressRatio: Double
)

/** 目数边界常量：边界值归属规则集中在此，改口径只动这一处。 */
internal object RollcrushstepBounds {
    const val MESH_COARSE_MAX = 40.0    // 40 目整归入中粉（高阶），见 Host 注释
    const val MESH_MEDIUM_MAX = 80.0    // 80 目整归入细粉（高阶）
    const val MESH_FINE_MAX = 120.0     // 120 目整归入极细粉（高阶）

    const val STAGE_COUNT = 5            // 五阶总数，进度比例分母固定取此值
    const val MIN_STAGE_MINUTES = 2.0    // 单阶工时下限：短于此值视为记录异常
}
