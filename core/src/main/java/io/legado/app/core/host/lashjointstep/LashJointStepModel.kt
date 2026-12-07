package io.legado.app.core.host.lashjointstep

/**
 * 扎排分阶模型（lashjointstep）。
 *
 * 口径：竹料按竹径落入五道工序阶——选竹、削节、排铺、扎捆、下水；
 * 四道竹径边界把竹径区间切成五段。本包只做扎排工艺注记，不涉及舟楫、舟桥、帆樯、渔具口径。
 */

/**
 * 五道工序阶。
 *
 * order 为工序先后序号：选竹最先，下水最后。note 记录该阶对竹径的工艺要求，供注记与排程对照。
 */
enum class LashJointStage(val order: Int, val title: String, val note: String) {
    SELECT(1, "选竹", "细弱竹先入初选，验直顺与虫蛀，定去留"),
    SHAVE(2, "削节", "削平竹节突起，消除捆扎时的支点缝隙"),
    LAY(3, "排铺", "竹杆并排铺幅，对齐头尾与径级"),
    BIND(4, "扎捆", "横档穿藤扎紧，控制间距与拱度"),
    LAUNCH(5, "下水", "试水吃水与偏载，合格后交付浮用");

    companion object {
        /** 按序号取阶；序号越界返回 null，由 Host 走非法分支。 */
        fun byOrder(order: Int): LashJointStage? = values().firstOrNull { it.order == order }
    }
}

/**
 * 四道竹径边界（厘米）。
 *
 * 边界值归属规则（写死）：恰等于边界值的竹径归入较低阶（区间左闭右开，首段左闭）。
 * 理由：边界径在低阶档内已能满足该阶工艺要求，归低阶可避免同一根竹被重复升阶、重复计工；
 * 若归高阶，则临界竹要多走一道本不必要的工序。
 */
object LashJointBoundary {
    const val B1: Double = 2.0
    const val B2: Double = 4.0
    const val B3: Double = 6.0
    const val B4: Double = 8.0

    /** 边界列表，供测试与注记逐条对照。 */
    fun all(): List<Double> = listOf(B1, B2, B3, B4)

    /** 归属规则文案，随模型固化，避免 Host 与测试各写一套说法。 */
    const val OWNERSHIP: String = "边界值归低阶：d ≤ 边界值计入左侧较低工序阶"
}

/**
 * 单阶工艺要求：适用竹径区间、所用工具、每根竹杆耗工（工分）。
 * 为什么把工具与耗工写进模型：排程与备料要按阶估工，口径随工序定义一处维护，
 * 不在 Host 与 Stats 里各写一份经验值。
 */
data class StageRequirement(
    val stage: LashJointStage,
    val minCm: Double,
    val maxCm: Double,
    val tool: String,
    val laborPerPole: Double,
)

/** 耗工计量单位：工分；与 StageRequirement.laborPerPole 配套，文案口径统一在此。 */
const val LABOR_UNIT: String = "工分"

/** 分阶结果；非法入参返回确定对象，stageCode 为 0 表示未分阶，不抛异常、不留 null 引用。 */
data class LashJointStepResult(
    val stageCode: Int,
    val stageTitle: String,
    val diameterCm: Double,
    val errorCode: Int,
    val message: String,
) {
    companion object {
        const val CODE_OK: Int = 0
        const val CODE_INVALID: Int = 1
        const val CODE_NAN: Int = 2

        /** 合法分阶结果。 */
        fun valid(stage: LashJointStage, diameterCm: Double): LashJointStepResult =
            LashJointStepResult(stage.order, stage.title, diameterCm, CODE_OK, "竹径落入${stage.title}阶")

        /** 非法兜底：未分阶，数值保留原始读数便于回溯。 */
        fun invalid(errorCode: Int, diameterCm: Double, message: String): LashJointStepResult =
            LashJointStepResult(0, "未分阶", diameterCm, errorCode, message)
    }
}
