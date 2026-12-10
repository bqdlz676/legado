package io.legado.app.core.host.aqueductblank

/**
 * 空态兜底域模型：空井/零井深/负桶容/全 NaN/极巨/极微六类输入各返确定对象。
 * 纯 JVM 兜底件：任何分支都不出 null、不出 NaN/无穷、不抛异常。
 */

/**
 * 待检入参，与井具折算域同量纲。
 *
 * @param diameterM 井径（米）
 * @param depthM 井深（米）
 * @param capacityL 桶容（升）
 * @param ropeLengthM 绳长（米）
 * @param waterRatio 水面占井深比值 [0,1]，空井判近零
 */
data class AqueductblankSpec(
    val diameterM: Double,
    val depthM: Double,
    val capacityL: Double,
    val ropeLengthM: Double,
    val waterRatio: Double
)

/**
 * 场景枚举：六类异常各占一档，Ok 为正常档。
 */
enum class AqueductblankScenario {
    /** 入参全部在界内 */
    Ok,

    /** 空井：井深在册但水面比值近零，可取水量为零 */
    EmptyWell,

    /** 零井深：井深为零，井筒不存在 */
    ZeroDepth,

    /** 负桶容：桶容小于零，物理口径错误 */
    NegativeCapacity,

    /** 全 NaN：五个数值入参全部非有限 */
    AllNaN,

    /** 极巨：任一入参接近 Double 上界，折算会溢出 */
    ExtremeHuge,

    /** 极微：任一非零入参小于 epsilon，贴近浮点噪声 */
    ExtremeMicro
}

/**
 * 严重度：供上游决定是否拦截。
 */
enum class AqueductblankSeverity {
    /** 提示：不影响使用 */
    Info,

    /** 警告：数值可疑，建议复核 */
    Warn,

    /** 错误：口径非法，须修复后再折算 */
    Error,

    /** 致命：数据缺测，无法参与任何计算 */
    Fatal
}

/**
 * 兜底报告：safe 字段全部为有限确定值，非法口径落零并附建议。
 *
 * @param scenario 命中场景
 * @param severity 严重度
 * @param safeDiameterM 清洗后井径（米），非法落零
 * @param safeDepthM 清洗后井深（米），非法落零
 * @param safeCapacityL 清洗后桶容（升），非法落零
 * @param safeRopeMarginM 清洗后绳索余量（米），非法落零
 * @param safeRatio 清洗后水面比值，裁剪到 [0,1]
 * @param suggestion 修复建议文案，非空
 * @param recovered 是否已洗出可用有限值
 * @param finiteFields 入参中有限值个数（0 到 5），反映数据缺测面
 * @param severityCode 严重度序数：Info 0 / Warn 1 / Error 2 / Fatal 3
 * @param scenarioCode 场景序数，供统计件分栏对账
 */
data class AqueductblankReport(
    val scenario: AqueductblankScenario,
    val severity: AqueductblankSeverity,
    val safeDiameterM: Double,
    val safeDepthM: Double,
    val safeCapacityL: Double,
    val safeRopeMarginM: Double,
    val safeRatio: Double,
    val suggestion: String,
    val recovered: Boolean,
    val finiteFields: Int,
    val severityCode: Int,
    val scenarioCode: Int
)

/**
 * 宿主状态：Empty 未入参，Ready 出兜底报告，Failed 保留对齐位，Degraded 占位。
 */
sealed interface AqueductblankState {

    /** 尚未接收入参的初始态 */
    data object Empty : AqueductblankState

    /** 检查完成态：六类场景与正常档都走这里，保证调用方拿到确定对象 */
    data class Ready(val report: AqueductblankReport, val scenario: AqueductblankScenario) : AqueductblankState

    /** 对齐占位：本域兜底链路不产生外部失败 */
    data class Failed(val reason: String) : AqueductblankState

    /** 降级占位：本域无降级路径 */
    data object Degraded : AqueductblankState
}
