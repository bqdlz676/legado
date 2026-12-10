package io.legado.app.core.host.crackleblank

// 六种兜底（blank）：空釉层、零釉厚、负着色量、参数全 NaN、极巨超上限、极微低于下限。
// 为什么每种输入都返回确定对象：兜底路径出现在批量评测的最末端，任何 null 或异常都会
// 打断整批报表；归一化后的量留在界内，下游可以直接接着用，不必再判空。
// 适用条件：模型只承载兜底结果；判定与归一化规则在 Host，界值集中在本文件 Bounds。

/** 兜底类别。NONE 表示输入合法、未触发兜底；其余六类与任务口径一一对应。 */
enum class CrackleBlankKind {
    NONE,
    EMPTY_GLAZE,
    ZERO_THICKNESS,
    NEGATIVE_COLORANT,
    ALL_NAN,
    OVERSIZED,
    UNDER_MIN
}

/**
 * 兜底结果对象。
 * normalizedThicknessMm / normalizedColorantPercent 为归一化后的界内确定值；
 * note 说明触发原因与处置口径，非空，供报表留档。
 */
data class CrackleBlankFallback(
    val kind: CrackleBlankKind,
    val normalizedThicknessMm: Double,
    val normalizedColorantPercent: Double,
    val note: String
)

/** 兜底严重度：INFO 提示留档，WARN 需复测，BLOCKING 不得进入发色统计。 */
enum class CrackleSeverity(val label: String) {
    INFO("提示"),
    WARN("待复测"),
    BLOCKING("拦截")
}

/**
 * 审计记录：在兜底结果上附严重度与复测提示，供质量留档逐条追溯。
 * 为什么单独成层：兜底对象保证可计算，审计记录保证可追责，两层拆开后改提示文案不动分拣规则。
 */
data class CrackleBlankAudit(
    val fallback: CrackleBlankFallback,
    val severity: CrackleSeverity,
    val retryHint: String
)

/** 兜底界值：与形制包同口径；改口径两处同步，避免兜底放行本应拦截的样本。 */
object CrackleBlankBounds {
    const val THICKNESS_MIN_MM = 0.1
    const val THICKNESS_MAX_MM = 5.0
    const val COLORANT_MIN_PERCENT = 0.0
    const val COLORANT_MAX_PERCENT = 25.0
}
