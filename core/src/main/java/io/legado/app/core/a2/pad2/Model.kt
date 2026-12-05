package io.legado.app.core.a2.pad2

/**
 * pad2 对齐填充内核模型（包内自声明，不跨包引用）。
 *
 * 三态口径：
 * - [PLAIN] 正常：源串窄于目标宽，按体例补齐且宽度不越界。
 * - [ASSUMED] 推定：多码点 / 多宽填充令牌重复后略微越出目标宽，结论按推定可用。
 * - [CLAMPED] 钳制：源串已宽于或等于目标宽，不做填充，原样返回。
 * - [INVALID] 非法：负目标宽、空填充令牌、零宽填充令牌。
 */
enum class PadMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 对齐体例。
 *
 * [LEFT] 补白落右侧；[RIGHT] 补白落左侧；[CENTER] 双侧均分，奇数余量归右侧。
 */
enum class PadAlign2 { LEFT, CENTER, RIGHT }

/**
 * 填充回执（只读）。
 *
 * @param original 原始文本
 * @param padded 补齐后的文本
 * @param targetWidth 目标显示宽度
 * @param sourceWidth 源串显示宽度
 * @param leftPad 左侧填充令牌重复次数
 * @param rightPad 右侧填充令牌重复次数
 * @param fill 实际使用的填充令牌（允许多码点）
 * @param align 实际对齐体例
 * @param mark 三态标记
 */
data class PadResult2(
    val original: String,
    val padded: String,
    val targetWidth: Int,
    val sourceWidth: Int,
    val leftPad: Int,
    val rightPad: Int,
    val fill: String,
    val align: PadAlign2,
    val mark: PadMark2,
)
