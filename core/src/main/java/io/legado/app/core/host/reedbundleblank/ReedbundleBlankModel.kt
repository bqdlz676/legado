package io.legado.app.core.host.reedbundleblank

/**
 * 六种兜底场景的数据模型（草编草束收束注记）。
 *
 * 适用条件：空席面、零席宽、负草茎径、参数全 NaN、极巨、极微六类坏输入，
 * 每一类都返回确定性兜底对象；禁止 null 字段，禁止抛异常。
 */
object ReedbundleBlankConst {

    /** 兜底样例席宽（厘米）：取家常小席尺寸，保证用料折算为正。 */
    const val FALLBACK_WIDTH_CM = 120.0

    /** 兜底样例席长（厘米）。 */
    const val FALLBACK_LENGTH_CM = 80.0

    /** 兜底样例草茎径（毫米）。 */
    const val FALLBACK_STEM_MM = 1.6

    /** 兜底成席面积（平方厘米）= 120 × 80，写死避免运行时再乘出 NaN。 */
    const val FALLBACK_AREA_CM2 = 9600.0

    /** 兜底编辫行数：按样例尺寸折算后向上取整，写死为确定值。 */
    const val FALLBACK_ROWS = 289

    /** 兜底草茎总长（厘米）：行数 × 席长 × 三股 × 绞合系数，写死为确定值。 */
    const val FALLBACK_STEM_CM = 77683.2

    /** 席面单边上限（厘米），与形制模块同口径。 */
    const val MAX_SIDE_CM = 300.0

    /** 席面单边下限（厘米）。 */
    const val MIN_SIDE_CM = 1.0

    /** 草茎径上限（毫米）。 */
    const val MAX_STEM_MM = 20.0

    /** 草茎径下限（毫米）。 */
    const val MIN_STEM_MM = 0.2

    /** 成功码：入参本身有效，未触发兜底。 */
    const val CODE_OK = 400
}

/** 六类兜底场景；code 同时作为对外错误码。 */
enum class BlankKind(val code: Int, val label: String) {
    EMPTY_SURFACE(401, "空席面"),
    ZERO_WIDTH(402, "零席宽"),
    NEGATIVE_DIAMETER(403, "负草茎径"),
    ALL_NAN(404, "参数全 NaN"),
    OVERSIZED(405, "极巨"),
    UNDERSIZED(406, "极微");

    companion object {
        /** 六类场景全列表，用于覆盖度自检。 */
        fun all(): List<BlankKind> = entries.toList()
    }
}

/** 兜底入参：三个字段可空，空即视作缺料。 */
data class BlankInput(
    val widthCm: Double?,
    val lengthCm: Double?,
    val stemDiameterMm: Double?
)

/**
 * 兜底结果。
 *
 * @param fallbackAreaCm2 兜底面积，恒为正数。
 * @param fallbackRowCount 兜底行数，恒不小于 1。
 * @param fallbackStemLengthCm 兜底草茎总长，恒为正数。
 * @param repaired 是否由坏输入修复到可用样例；有效入参记 false。
 * @param note 处置说明，写明判定理由与兜底口径。
 */
data class BlankResult(
    val kind: BlankKind,
    val code: Int,
    val message: String,
    val fallbackAreaCm2: Double,
    val fallbackRowCount: Int,
    val fallbackStemLengthCm: Double,
    val repaired: Boolean,
    val note: String
)

/** 兜底样例规格：固定尺寸与用料折算，供多处复用同一口径。 */
data class FallbackSpec(
    val widthCm: Double,
    val lengthCm: Double,
    val stemDiameterMm: Double,
    val areaCm2: Double,
    val rowCount: Int,
    val stemLengthCm: Double
)

/** 处置状态：坏输入已修复到样例，或有效入参原样保留。 */
enum class RepairState {
    /** 由坏输入修复到样例规格。 */
    REPAIRED,

    /** 入参本身有效，未做替换。 */
    AS_IS
}
