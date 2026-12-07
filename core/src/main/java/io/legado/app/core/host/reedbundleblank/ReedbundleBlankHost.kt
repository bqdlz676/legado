package io.legado.app.core.host.reedbundleblank

import kotlin.math.isNaN

/**
 * 六种兜底场景的判定与修复入口（Host 层）。
 *
 * 判定顺序自上而下，先判缺料与 NaN，再判零、负、越界；
 * 每一类坏输入都落到固定样例尺寸上，结果对象字段齐全、无 null、不抛异常。
 */
class ReedbundleBlankHost {

    /** 按入参判定场景并返回兜底结果。 */
    fun resolve(input: BlankInput): BlankResult {
        if (isValid(input)) {
            // 入参有效：返回样例口径结果，repaired 记 false，表示未做修复。
            return BlankResult(
                kind = BlankKind.EMPTY_SURFACE,
                code = ReedbundleBlankConst.CODE_OK,
                message = "入参有效，未触发兜底",
                fallbackAreaCm2 = ReedbundleBlankConst.FALLBACK_AREA_CM2,
                fallbackRowCount = ReedbundleBlankConst.FALLBACK_ROWS,
                fallbackStemLengthCm = ReedbundleBlankConst.FALLBACK_STEM_CM,
                repaired = false,
                note = "有效入参不替换工艺值；此处样例字段仅作口径参照"
            )
        }
        val kind = classify(input)
        return fallback(kind, messageFor(kind), noteFor(kind))
    }

    /** 批量兜底：逐条独立 resolve，单条坏输入不拖累其余条目。 */
    fun resolveBatch(inputs: List<BlankInput>): List<BlankResult> {
        val out = ArrayList<BlankResult>(inputs.size)
        for (item in inputs) {
            out.add(resolve(item))
        }
        return out
    }

    /** 暴露场景判定：与 resolve 同一套顺序，便于上层只分类不落结果。 */
    fun classify(input: BlankInput): BlankKind {
        val width = input.widthCm
        val length = input.lengthCm
        val diameter = input.stemDiameterMm

        // 第一类：字段缺失，席面为空，按缺料兜底。
        if (width == null || length == null || diameter == null) {
            return BlankKind.EMPTY_SURFACE
        }

        // 第二类：三个参数全为 NaN，数值口径彻底失效。
        if (width.isNaN() && length.isNaN() && diameter.isNaN()) {
            return BlankKind.ALL_NAN
        }

        // 第三类：边长为零（含非正的零边长），席面展不开。
        if (width <= 0.0 || length <= 0.0) {
            return BlankKind.ZERO_WIDTH
        }

        // 第四类：草茎径为负，方向无工艺含义。
        if (diameter < 0.0) {
            return BlankKind.NEGATIVE_DIAMETER
        }

        // 单边 NaN（未全 NaN）同样不进公式，归全失口径。
        if (width.isNaN() || length.isNaN() || diameter.isNaN()) {
            return BlankKind.ALL_NAN
        }

        // 第五类：极巨下料，超出可编范围。
        if (width > ReedbundleBlankConst.MAX_SIDE_CM ||
            length > ReedbundleBlankConst.MAX_SIDE_CM ||
            diameter > ReedbundleBlankConst.MAX_STEM_MM
        ) {
            return BlankKind.OVERSIZED
        }

        // 第六类：极微边角，低于可编下限。
        return BlankKind.UNDERSIZED
    }

    /** 兜底样例规格：集中取常量，避免各处手抄数值。 */
    fun spec(): FallbackSpec = FallbackSpec(
        widthCm = ReedbundleBlankConst.FALLBACK_WIDTH_CM,
        lengthCm = ReedbundleBlankConst.FALLBACK_LENGTH_CM,
        stemDiameterMm = ReedbundleBlankConst.FALLBACK_STEM_MM,
        areaCm2 = ReedbundleBlankConst.FALLBACK_AREA_CM2,
        rowCount = ReedbundleBlankConst.FALLBACK_ROWS,
        stemLengthCm = ReedbundleBlankConst.FALLBACK_STEM_CM
    )

    /** 第一类兜底：空席面。 */
    fun emptySurface(): BlankResult = fallback(
        BlankKind.EMPTY_SURFACE,
        messageFor(BlankKind.EMPTY_SURFACE),
        noteFor(BlankKind.EMPTY_SURFACE)
    )

    /** 第二类兜底：零席宽。 */
    fun zeroWidth(): BlankResult = fallback(
        BlankKind.ZERO_WIDTH,
        messageFor(BlankKind.ZERO_WIDTH),
        noteFor(BlankKind.ZERO_WIDTH)
    )

    /** 第三类兜底：负草茎径。 */
    fun negativeDiameter(): BlankResult = fallback(
        BlankKind.NEGATIVE_DIAMETER,
        messageFor(BlankKind.NEGATIVE_DIAMETER),
        noteFor(BlankKind.NEGATIVE_DIAMETER)
    )

    /** 第四类兜底：参数全 NaN。 */
    fun allNan(): BlankResult = fallback(
        BlankKind.ALL_NAN,
        messageFor(BlankKind.ALL_NAN),
        noteFor(BlankKind.ALL_NAN)
    )

    /** 第五类兜底：极巨。 */
    fun oversized(): BlankResult = fallback(
        BlankKind.OVERSIZED,
        messageFor(BlankKind.OVERSIZED),
        noteFor(BlankKind.OVERSIZED)
    )

    /** 第六类兜底：极微。 */
    fun undersized(): BlankResult = fallback(
        BlankKind.UNDERSIZED,
        messageFor(BlankKind.UNDERSIZED),
        noteFor(BlankKind.UNDERSIZED)
    )

    /** 入参是否有效：非空、非 NaN、为正且落在工艺上下限内。 */
    private fun isValid(input: BlankInput): Boolean {
        val width = input.widthCm ?: return false
        val length = input.lengthCm ?: return false
        val diameter = input.stemDiameterMm ?: return false
        if (width.isNaN() || length.isNaN() || diameter.isNaN()) return false
        if (width <= 0.0 || length <= 0.0 || diameter <= 0.0) return false
        if (width > ReedbundleBlankConst.MAX_SIDE_CM || length > ReedbundleBlankConst.MAX_SIDE_CM) return false
        if (diameter > ReedbundleBlankConst.MAX_STEM_MM) return false
        if (width < ReedbundleBlankConst.MIN_SIDE_CM || length < ReedbundleBlankConst.MIN_SIDE_CM) return false
        if (diameter < ReedbundleBlankConst.MIN_STEM_MM) return false
        return true
    }

    /** 各场景对外说明文案。 */
    private fun messageFor(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_SURFACE -> "席面参数缺失，按空席面兜底"
        BlankKind.ZERO_WIDTH -> "席宽或席长为零，按零席宽兜底"
        BlankKind.NEGATIVE_DIAMETER -> "草茎径为负，按负径兜底"
        BlankKind.ALL_NAN -> "参数全为 NaN，按全失口径兜底"
        BlankKind.OVERSIZED -> "尺寸或茎径超上限，按极巨兜底"
        BlankKind.UNDERSIZED -> "尺寸或茎径低于下限，按极微兜底"
    }

    /** 各场景处置理由，写明为什么换样例值。 */
    private fun noteFor(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_SURFACE -> "缺失字段以家常小席样例补齐，不保留空指针"
        BlankKind.ZERO_WIDTH -> "零边长无面积可言，行数与用料改由样例尺寸确定"
        BlankKind.NEGATIVE_DIAMETER -> "负径不参与辫宽折算，茎径换样例值 1.6 毫米"
        BlankKind.ALL_NAN -> "NaN 不参与任何比较与乘法，直接换样例尺寸重算"
        BlankKind.OVERSIZED -> "极巨料不细算用料，只给样例规模作备料参照"
        BlankKind.UNDERSIZED -> "极微料不成席，样例值仅作最小可编参照"
    }

    /** 统一兜底对象构造：面积、行数、用料恒为确定正值。 */
    private fun fallback(kind: BlankKind, message: String, note: String): BlankResult {
        return BlankResult(
            kind = kind,
            code = kind.code,
            message = message,
            fallbackAreaCm2 = ReedbundleBlankConst.FALLBACK_AREA_CM2,
            fallbackRowCount = ReedbundleBlankConst.FALLBACK_ROWS,
            fallbackStemLengthCm = ReedbundleBlankConst.FALLBACK_STEM_CM,
            repaired = true,
            note = note
        )
    }
}
