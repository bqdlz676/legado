package io.legado.app.core.host.eclipseblank

/**
 * 六种必须兜底的输入情形。
 * 为什么枚举写死：空态口径要可回源，测试逐情形断言；tag 是对外固定称谓，不随入参变化。
 */
enum class EclipseBlankCase(val tag: String) {
    EMPTY_SAMPLES("空采样"),
    SINGLE_POINT("单点"),
    STATIONARY("静止"),
    ALL_NAN("角度全NaN"),
    EXTREME_BRIGHT("极亮"),
    EXTREME_DARK("极暗")
}

/**
 * 兜底输入。
 * sampleCount 为采样条数；brightness 为原始亮度；durationSec 为原始时长，
 * 非法值由 Host 统一夹取或归零，Model 不做清洗。
 */
data class EclipseBlankInput(
    val case: EclipseBlankCase,
    val sampleCount: Int,
    val brightness: Double,
    val durationSec: Double
)

/**
 * 兜底报告。
 * safeBrightness / safeDuration 为清洗后的确定值；fallbackApplied 标记是否启用了兜底口径；
 * notes 记录迂回方案，保证空态也能向调用方交代处置原因。
 */
data class EclipseBlankReport(
    val caseTag: String,
    val sampleCount: Int,
    val safeBrightness: Double,
    val safeDuration: Double,
    val levelTag: String,
    val fallbackApplied: Boolean,
    val notes: List<String>
)

/** 宿主对外状态：任何情形都解析为 Resolved，不出现 null 状态。 */
sealed class EclipseBlankState {
    data class Resolved(val report: EclipseBlankReport) : EclipseBlankState()
}

/** 宿主动作：承载待兜底输入，不含平台依赖。 */
sealed class EclipseBlankAction {
    data class Resolve(val input: EclipseBlankInput) : EclipseBlankAction()
}

/**
 * 兜底严重度。
 * INFO 为提示性收敛，WARN 为数据缺失需要补采，FALLBACK 为强制零值或截断；
 * 分级写死，便于空态面板按严重度选择提示样式。
 */
enum class EclipseBlankSeverity(val label: String) {
    INFO("提示"),
    WARN("缺失"),
    FALLBACK("兜底")
}

/**
 * 诊断记录。
 * recoveryPath 写明迂回处置路径；retryable 标记是否可通过重新采样恢复，
 * 不可重试的情形（静止、极亮、极暗）不会进入补采队列。
 */
data class EclipseBlankDiagnosis(
    val caseTag: String,
    val severity: EclipseBlankSeverity,
    val recoveryPath: String,
    val retryable: Boolean
)

/**
 * 兜底口径阈值。
 * brightCeiling 为极亮截断线，darkFloor 为极暗归零线，visibleFloor 为可见亮度下限；
 * 阈值集中配置，避免判定逻辑里散落魔法数字，后续调口径只改这一处。
 */
data class EclipseBlankPolicy(
    val brightCeiling: Double,
    val darkFloor: Double,
    val visibleFloor: Double
) {
    companion object {
        /** 默认口径：1.0 为标度上限，0.0 为下限，可见下限取零。 */
        val Default = EclipseBlankPolicy(brightCeiling = 1.0, darkFloor = 0.0, visibleFloor = 0.0)
    }
}
