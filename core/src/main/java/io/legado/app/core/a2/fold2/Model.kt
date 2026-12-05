package io.legado.app.core.a2.fold2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：折叠管线直接命中，无推定 / 钳制 / 非法情形。
 * - [ASSUMED] 推定：码点落在折叠表之外，原样透传，留待上层复核。
 * - [CLAMPED] 钳制：折叠键超出长度上限，按码点截断回合法长度。
 * - [INVALID] 非法：空串无法生成折叠键。
 */
enum class FoldMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 折叠工序体例：按管线顺序留痕哪一步改动了文本。
 *
 * [WIDTH_NORM] 全 / 半角归一；[CASE_FOLD] 大小写折叠；
 * [COMPAT_SIMPLIFY] 兼容分解简化（连字 / 不换行空白等）；[PASSTHROUGH] 三步均未改动。
 */
enum class FoldStep2 { WIDTH_NORM, CASE_FOLD, COMPAT_SIMPLIFY, PASSTHROUGH }

/**
 * 折叠回执（只读）。
 *
 * @param original 原始入串
 * @param folded 折叠结果串
 * @param steps 命中的工序序列（按管线先后）
 * @param mark 三态标记
 */
data class FoldToken2(
    val original: String,
    val folded: String,
    val steps: List<FoldStep2>,
    val mark: FoldMark2,
)

/**
 * 折叠键回执（只读）：用于等值归并的归一键。
 *
 * @param key 归一后的折叠键（空白已压实并去首尾）
 * @param codepoints 折叠键码点序列
 * @param mark 三态标记
 */
data class FoldKey2(
    val key: String,
    val codepoints: List<Int>,
    val mark: FoldMark2,
)
