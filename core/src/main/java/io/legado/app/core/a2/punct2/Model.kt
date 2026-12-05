package io.legado.app.core.a2.punct2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：文本无需规整。
 * - [ASSUMED] 推定：半角标点按中文语境启发式归一成全角，语境依据可被上层复核。
 * - [CLAMPED] 钳制：连续标点长度被压到上限（省略号 / 叠用叹问号等）。
 * - [INVALID] 非法：空串或不可解析，不进入正文排版。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 标点与空白规整回执。
 *
 * @param original 输入原文
 * @param normalized 规整后文本
 * @param fullWidthConverted 半角 → 全角标点转换个数
 * @param collapsedRuns 连续标点被压缩的段数
 * @param leadingIndentStripped 段首缩进被剥离的字符数
 * @param invisibleRemoved 不可见字符清除个数
 * @param whitespaceCompressed 段内空白被压缩的处数
 * @param mark 三态标记
 * @param invalid 是否非法输入（空串）
 */
data class PunctReport2(
    val original: String,
    val normalized: String,
    val fullWidthConverted: Int,
    val collapsedRuns: Int,
    val leadingIndentStripped: Int,
    val invisibleRemoved: Int,
    val whitespaceCompressed: Int,
    val mark: Mark2,
    val invalid: Boolean,
)
