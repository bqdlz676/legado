package io.legado.app.core.host.papercutform

/**
 * papercutform 纸样形制：输入纸幅长宽、折叠次数、单层厚度，
 * 推算展开面面积、可剪弧长、叠层总厚。
 * 本文件只承载口径与数据契约，不含判定流程；判定集中在 Host，汇总集中在 Stats。
 */

/** 形制口径上限与下限：单位毫米，取值来自常见手工剪纸纸幅与宣纸厚度区间，超出即判越界。 */
object FormSpec {
    // 纸幅单边上限：超过该值视为录入错误，避免把厘米当毫米造成面积爆量。
    const val MAX_DIM_MM: Double = 10_000.0
    // 纸幅单边下限：薄于该值视为极微兜底，不参与正常形制推算。
    const val MIN_DIM_MM: Double = 0.5
    // 单层厚度上限：毫米级，厚卡纸超出此值不再按叠层剪纸口径处理。
    const val MAX_THICK_MM: Double = 5.0
    // 单层厚度下限：低于此值视为极薄，按兜底口径归一。
    const val MIN_THICK_MM: Double = 0.01
    // 折叠次数上限：2^12 层已超过手工可剪层数，再大既不现实也有整数溢出风险。
    const val MAX_FOLD: Int = 12
}

/** 错误码口径：0 为通过，其余按入参类别分别编号，便于上层按码分流而不靠抛异常。 */
object FormCode {
    // 正常出参，三项形制推算全部有效。
    const val OK: Int = 0
    // 纸幅宽度非法：非正、越界或非有限值。
    const val BAD_WIDTH: Int = 1
    // 纸幅长度非法：与宽度同口径，单列编号便于定位是哪一边录入出错。
    const val BAD_LENGTH: Int = 2
    // 折叠次数非法：负整数、超上限或非有限整数。
    const val BAD_FOLD: Int = 3
    // 单层厚度非法：非正、越界或非有限值。
    const val BAD_THICK: Int = 4
    // 全量非数字（NaN）：任一浮点入参为 NaN 时单独编号，与普通越界区分。
    const val ALL_NAN: Int = 5
    // 无穷大：浮点入参为正负无穷，无法参与面积与厚度乘法。
    const val INFINITE: Int = 6
}

/** 折叠轴向：对折时被折半的边；长轴对折收长度，宽轴对折收宽度，交替进行以保持叠块方正。 */
enum class FoldAxis {
    // 沿长度方向对折：长边减半，宽度不变。
    LENGTH_HALF,
    // 沿宽度方向对折：宽边减半，长度不变。
    WIDTH_HALF
}

/** 折后轮廓：记录折到最后一层时的纸幅两边尺寸，供粗剪阶段估剪下刀范围。 */
data class FoldedOutline(
    // 折后宽度，毫米；仅在入参合法时有效。
    val foldedWidthMm: Double,
    // 折后长度，毫米；仅在入参合法时有效。
    val foldedLengthMm: Double,
    // 历次对折轴向序列；长度等于折叠次数，0 次对折时为空表。
    val axes: List<FoldAxis>
)

/** 纸样形制入参：宽、长、折叠次数、单层厚度；全部用原始值承载，是否合法由 Host 判定。 */
data class PapercutFormInput(
    // 纸幅宽度，毫米；必须为有限正数且落在 [MIN_DIM_MM, MAX_DIM_MM]。
    val widthMm: Double,
    // 纸幅长度，毫米；口径与宽度一致。
    val lengthMm: Double,
    // 折叠次数；每次对折使层数翻倍，取值整数区间 [0, MAX_FOLD]。
    val foldCount: Int,
    // 单层纸张厚度，毫米；必须为有限正数且落在 [MIN_THICK_MM, MAX_THICK_MM]。
    val layerThicknessMm: Double
)

/** 纸样形制出参：合法时承载三项推算值，非法时回填哨兵零值并带错误码，绝不返回 null。 */
data class PapercutFormResult(
    // 是否通过口径校验；false 时下列数值字段为哨兵零，不可当作真实量使用。
    val ok: Boolean,
    // 错误码，取值见 FormCode；OK 表示推算有效。
    val code: Int,
    // 人可读的判定说明，注明越界类别与适用条件，便于工艺注记留痕。
    val message: String,
    // 展开面面积，平方毫米；= 宽 × 长，仅在 ok 时有效。
    val unfoldedAreaMm2: Double,
    // 可剪弧长，毫米；= 展开轮廓周长，仅在 ok 时有效。
    val cuttableArcMm: Double,
    // 叠层总厚，毫米；= 单层厚 × 折后层数，仅在 ok 时有效。
    val foldedThicknessMm: Double,
    // 折后层数：对折一次层数翻倍，0 次对折为 1 层；仅在 ok 时有效。
    val layerCount: Int,
    // 展开轮廓周长，毫米；= 2 ×（宽 + 长），作为可剪弧长的中间量一并留档。
    val perimeterMm: Double
)
