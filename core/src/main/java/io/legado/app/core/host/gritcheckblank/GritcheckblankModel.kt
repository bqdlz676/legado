package io.legado.app.core.host.gritcheckblank

// 本包只做药碾工艺兜底注记：六种异常形制输入各回确定对象，不允许 null、不允许抛异常。

/** 待兜底的形制输入：三个几何量，允许出现 0、负值、NaN、超界值，由 Host 层识别。 */
data class BlankInput(
    val lengthCm: Double,
    val mouthWidthCm: Double,
    val rollerDiameterCm: Double
)

/**
 * 六种兜底模式加正常态。
 * 顺序即识别优先级：ALL_NAN 最先判，避免 NaN 参与大小比较误落到越界档。
 */
enum class BlankMode {
    NORMAL,          // 参数全部落在工艺区间
    EMPTY_TROUGH,   // 空碾槽：槽长非正，视为无槽可碾
    ZERO_MOUTH,     // 零槽口宽：槽口封死，无法铺料
    NEGATIVE_ROLLER,// 负碾轮径：轮体尺寸方向非法
    ALL_NAN,        // 参数全 NaN：上游未传形制数据
    OVERSIZED,      // 极巨：任一参数超上限
    UNDERSIZED      // 极微：任一参数低于下限（但为正）
}

/** 单字段体检状态：逐字段标注缺参、零值、负值、超巨、极微或正常。 */
enum class FieldStatus {
    OK,        // 落在区间内
    MISSING,   // NaN 缺参
    ZERO,      // 零值
    NEGATIVE,  // 负值
    OVER,      // 超上限
    UNDER      // 低于下限（正值）
}

/** 单字段诊断记录：fieldName 注明是槽长/槽口宽/轮径，safeValue 为回填后的安全量。 */
data class FieldDiagnosis(
    val fieldName: String,
    val status: FieldStatus,
    val rawValue: Double,
    val safeValue: Double
)

/** 兜底结果：recovered=true 表示已用安全默认值回填；三个安全量恒为有限正数。 */
data class BlankOutcome(
    val mode: BlankMode,
    val recovered: Boolean,
    val safeLength: Double,
    val safeWidth: Double,
    val safeDiameter: Double,
    val note: String
)

/** 兜底区间与安全默认值：与药碾形制包口径一致，单独登记避免跨包引用。 */
internal object BlankLimits {
    const val MIN_LENGTH_CM = 10.0
    const val MAX_LENGTH_CM = 300.0
    const val MIN_WIDTH_CM = 3.0
    const val MAX_WIDTH_CM = 60.0
    const val MIN_DIAMETER_CM = 2.0
    const val MAX_DIAMETER_CM = 40.0

    const val DEFAULT_LENGTH_CM = 60.0    // 回填用中型槽长
    const val DEFAULT_WIDTH_CM = 10.0     // 回填用中型槽口宽
    const val DEFAULT_DIAMETER_CM = 8.0   // 回填用中型碾轮径

    const val FIELD_LENGTH = "槽长"
    const val FIELD_WIDTH = "槽口宽"
    const val FIELD_DIAMETER = "碾轮径"
}
