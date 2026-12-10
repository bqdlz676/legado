package io.legado.app.core.host.hiltsocketblank

/**
 * 六种兜底数据模型（hiltsocketblank）。
 * 口径：空剑身、零刃宽、负脊厚、参数全 NaN、极巨、极微六种输入，
 * 各自返回确定性对象；字段不允许 null，宿主不允许抛异常。
 */

/** 六种兜底场景，编号固定，便于台账与测试逐项对照。 */
enum class FallbackKind(val code: Int, val label: String) {
    EMPTY_BLADE(1, "空剑身"),
    ZERO_WIDTH(2, "零刃宽"),
    NEGATIVE_SPINE(3, "负脊厚"),
    ALL_NAN(4, "参数全 NaN"),
    OVERSIZED(5, "极巨超限"),
    UNDERSIZED(6, "极微不足")
}

/** 兜底请求：场景 + 原始三项尺寸；原始值允许脏，宿主负责清洗。 */
data class FallbackRequest(
    val kind: FallbackKind,
    val lengthMm: Double,
    val widthMm: Double,
    val spineThicknessMm: Double
)

/** 兜底响应：清洗后的确定性尺寸、安全面积、说明信息、场景码；全部字段非空。 */
data class FallbackResponse(
    val kind: FallbackKind,
    val canonicalLengthMm: Double,
    val canonicalWidthMm: Double,
    val canonicalThicknessMm: Double,
    val safeAreaSqMm: Double,
    val message: String,
    val code: Int
)

/** 兜底边界：与形制包口径一致，独立写死避免跨包耦合。 */
object FallbackBounds {
    const val MIN_LENGTH_MM = 10.0
    const val MAX_LENGTH_MM = 2000.0
    const val MIN_WIDTH_MM = 1.0
    const val MAX_WIDTH_MM = 100.0
    const val MIN_THICKNESS_MM = 0.5
    const val MAX_THICKNESS_MM = 20.0

    /** 清洗后的默认参照尺寸：取区间中低位，保证安全面积为正有限值。 */
    const val DEFAULT_LENGTH_MM = 300.0
    const val DEFAULT_WIDTH_MM = 30.0
    const val DEFAULT_THICKNESS_MM = 3.0
}
