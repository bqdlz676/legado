package io.legado.app.core.host.hollowsole

import kotlin.math.isFinite

/**
 * 凿齿分阶模型：把齿高（毫米）落到五道工序阶上。
 * 五阶为 选板 → 刨平 → 凿齿 → 装带 → 打磨；四档边界把齿高切成五段。
 * 本件只规约阶名、边界与回执码，不做排序与统计。
 */

/** 工序阶位：顺序即工艺先后，枚举下标与落阶段号一一对应。 */
enum class ToothStage(val label: String) {
    SELECT_BOARD("选板"),
    PLANE_FLAT("刨平"),
    CHISEL_TOOTH("凿齿"),
    STRAP_ON("装带"),
    POLISH("打磨")
}

/** 分阶回执码：非法齿高不抛异常，按码分流。 */
enum class StageCode {
    OK,           // 齿高有限且在可判区间，落阶有效
    NON_FINITE,   // NaN 或无穷：无法比边界，先拦
    NEGATIVE,     // 负齿高：木作不存在向下凿的齿
    ABOVE_MAX     // 超齿高上限：齿过高不耐踏，不归入任何正常阶
}

/** 分阶结果：stage 为落阶位；非法回执时 stage 取首阶占位，bandIndex = -1。 */
data class StageResult(
    val stage: ToothStage,
    val bandIndex: Int,
    val code: StageCode,
    val reason: String
)

/** 分阶口径常数：四档边界与上限集中在此，边界归属规则见 Host 注释。 */
object HollowSoleSpec {
    /** 第一边界（毫米）：低于此值只到选板段。 */
    const val BOUNDARY_1 = 10.0
    /** 第二边界（毫米）：到此进入刨平之后段。 */
    const val BOUNDARY_2 = 20.0
    /** 第三边界（毫米）：到此进入凿齿之后段。 */
    const val BOUNDARY_3 = 30.0
    /** 第四边界（毫米）：达到此值直接落打磨段。 */
    const val BOUNDARY_4 = 40.0
    /** 齿高硬上限（毫米）：与形制包同口径，超此判 ABOVE_MAX。 */
    const val MAX_HEIGHT = 120.0

    /** 四档边界成表：顺序与五阶一一对应，便于 Host 逐段核对不漏边界。 */
    fun boundaries(): List<Double> = listOf(BOUNDARY_1, BOUNDARY_2, BOUNDARY_3, BOUNDARY_4)
}

/** 段位区间：下界含在本段，上界不含在本段（左闭右开），与边界归高阶口径一致。 */
data class StageBand(
    val stage: ToothStage,
    val lowerInclusive: Double,
    val upperExclusive: Double
)

/** 工序元信息：阶名之外带一句工艺说明，供注记与排程对照，不参与落阶判定。 */
object StageMeta {

    /** 取某阶工艺说明：一句话讲清这一阶做什么、为何排在该位置。 */
    fun description(stage: ToothStage): String = when (stage) {
        ToothStage.SELECT_BOARD -> "选板：挑纹理顺、无节疤的整块坯料"
        ToothStage.PLANE_FLAT -> "刨平：把板面刨到平直，为凿齿打底"
        ToothStage.CHISEL_TOOTH -> "凿齿：按齿高线在板底凿出前后双齿"
        ToothStage.STRAP_ON -> "装带：钉系鞋带袢，固定足面绑扎位"
        ToothStage.POLISH -> "打磨：砂光板边与齿棱，收尾防刺"
    }
}

/** 边界归属规则说明：把“左闭右开、边界归高阶”的口径固化为可回源文案。 */
object BoundaryRule {

    /** 归属方向说明：边界值一律推入下一高阶段，不留在低阶段尾。 */
    const val ATTRIBUTION = "边界值归高阶"

    /** 区间形状说明：下界含、上界不含，便于测试与注记统一理解。 */
    const val SHAPE = "左闭右开"

    /** 规则理由：边界达线即进入下一工序，避免同一边界被两阶重复认领。 */
    const val REASON = "齿高达到边界即视为进入下一阶；若归低阶会在排程上产生歧义"
}

/** 工序进度：阶位序号、总阶数与进度比，供进度条与排程定位。 */
data class StageProgress(
    val stage: ToothStage,
    val index: Int,
    val total: Int,
    val ratio: Double
)

/** 工序链路：当前阶前后邻阶成链，首尾端邻阶为 null，不回绕成环。 */
data class ChainLink(
    val current: ToothStage,
    val previous: ToothStage?,
    val next: ToothStage?
)

/** 校验器：先拦非有限值，再拦负值，再比上限；纯函数无副作用。 */
object HollowSoleValidator {

    /** 返回分阶回执码；不入参也不抛异常。 */
    fun validate(toothHeight: Double): StageCode {
        if (!toothHeight.isFinite()) return StageCode.NON_FINITE
        if (toothHeight < 0.0) return StageCode.NEGATIVE
        if (toothHeight > HollowSoleSpec.MAX_HEIGHT) return StageCode.ABOVE_MAX
        return StageCode.OK
    }

    /** 错误码转中文理由，随回执落工艺注记。 */
    fun reasonOf(code: StageCode): String = when (code) {
        StageCode.OK -> "齿高可分阶"
        StageCode.NON_FINITE -> "齿高含 NaN 或无穷，不能比边界"
        StageCode.NEGATIVE -> "齿高为负，凿齿不可向下"
        StageCode.ABOVE_MAX -> "齿高超上限，重心过高不耐踏"
    }
}
