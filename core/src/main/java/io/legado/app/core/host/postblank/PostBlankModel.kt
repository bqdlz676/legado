package io.legado.app.core.host.postblank

/**
 * 空态兜底模型：六种边界输入各归一个确定场景，返回非空对象，不许 null、不许崩。
 * 设计取向：坏数据在本层被识别并标注，而不是抛到上层打断流程。
 */

/** 一个驿站节点：label 站名，x/y 为坐标，miles 为到下一站的里程。 */
data class BlankStop(
    val label: String,
    val x: Double,
    val y: Double,
    val miles: Double
)

/**
 * 场景枚举。NORMAL 为常规路线；其余六类对应规约要求的边界输入。
 * 判定先后由 Host 写死，跨类命中时按枚举顺序的前置场景优先。
 */
enum class BlankScenario {
    NORMAL,
    EMPTY,
    SINGLE,
    ZERO_DISTANCE,
    ALL_NAN,
    MANY,
    TINY
}

/**
 * 兜底结果。所有计数与汇总都有确定取值：
 * 非有限里程不进求和但计入 finiteMilesCount 的反面；坐标同理。
 * note 用一句话说明命中场景与处置建议，便于上层展示与回查。
 */
data class BlankOutcome(
    val scenario: BlankScenario,
    val stopCount: Int,
    val totalMiles: Double,
    val avgMiles: Double,
    val maxMiles: Double,
    val finiteCoordCount: Int,
    val finiteMilesCount: Int,
    val note: String
)

/** 单站健康状态：逐站标注缺坐标、缺里程或重名，便于定点补采。 */
enum class StopStatus {
    VALID,
    MISSING_COORD,
    MISSING_MILES,
    DUPLICATE_LABEL
}

/** 场景严重度：0 为正常，数字越大越需要人工介入，供排序与预警配色。 */
enum class Severity(val level: Int, val advice: String) {
    NORMAL(0, "无需处置"),
    TINY(1, "核对里程单位"),
    SINGLE(1, "补充相邻站点"),
    ZERO_DISTANCE(2, "复核设站位置"),
    MANY(2, "分批加载与统计"),
    ALL_NAN(3, "重新采集坐标"),
    EMPTY(3, "补录整条路线")
}

/** 单站检查结论：status 列表与两类问题站单号并列，避免上层再扫一遍原表。 */
data class StopInspection(
    val statuses: List<StopStatus>,
    val missingCoordLabels: List<String>,
    val missingMilesLabels: List<String>,
    val duplicateLabels: List<String>
)

/** 空态识别的边界常量：坐标/里程有限性之外的软阈值，超出交业务层复核。 */
object BlankLimits {
    const val MANY_SOFT_CAP = 5000
    const val TINY_MILES = 1e-9
    const val LABEL_MAX_LENGTH = 32
}
