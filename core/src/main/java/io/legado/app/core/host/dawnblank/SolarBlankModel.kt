package io.legado.app.core.host.dawnblank

/**
 * 空态类别：六种兜底输入 + 正常态。
 * 类别优先级在 Host 中写死，同一输入只会落入其中一类。
 */
enum class BlankCategory {
    EMPTY_SAMPLES,   // 采样列表为空
    SINGLE_POINT,    // 仅单个采样点
    ALL_EQUAL_ANGLE, // 有效样本高度角全部相等
    ALL_NAN,         // 高度角全部为 NaN
    POLAR_DAY,       // 有效样本全部高于地平线（极昼）
    POLAR_NIGHT,     // 有效样本全部低于蒙影阈值（极夜）
    NORMAL           // 非空态，按正常采样处理
}

/** 兜底采样点；minute 为分钟数，altitude 为高度角。 */
data class BlankSample(val minute: Int, val altitude: Double)

/**
 * 诊断标志位：六类空态各一标志，正常态其余为 false。
 * 供上层逐项核对兜底覆盖，不依赖中文消息文本判断类别。
 */
data class BlankDiagnosis(
    val isEmpty: Boolean,
    val isSingle: Boolean,
    val allNan: Boolean,
    val polarDay: Boolean,
    val polarNight: Boolean,
    val allEqual: Boolean,
    val normal: Boolean
)

/**
 * 兜底提示：类别对应一段可展示的处置建议。
 * 提示只描述数据形态与下一步可补的采样，不抛出错误。
 */
data class BlankFallbackHint(val category: BlankCategory, val hint: String)

/**
 * 兜底结果：所有字段非空（双精度允许约定 NaN），fallbackApplied 标记是否走了兜底分支。
 * 上层验收可凭 fallbackApplied 与 category 断言空态被覆盖，不出现 null 与崩溃。
 */
data class BlankSafeResult(
    val category: BlankCategory,
    val sampleCount: Int,
    val dayLengthMinutes: Int,
    val maxAltitude: Double,
    val fallbackApplied: Boolean,
    val message: String
)
