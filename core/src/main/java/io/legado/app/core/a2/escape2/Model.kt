package io.legado.app.core.a2.escape2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：转义 / 反转义全部命中，无推定 / 钳制 / 非法情形。
 * - [ASSUMED] 推定：存在未识别序列，原文片段保留待上层复核。
 * - [CLAMPED] 钳制：百分号字节组不是合法 UTF-8，落点替换符 U+FFFD。
 * - [INVALID] 非法：空串无可解码内容。
 */
enum class EscapeMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 替换体例：HTML 实体 / 百分号编码 / 反斜杠转义 / 原样字符 / 非法序列。
 */
enum class EscapeKind2 { HTML_ENTITY, PERCENT, BACKSLASH, LITERAL, INVALID_SEQ }

/**
 * 单次替换回执（只读）。
 *
 * @param source 被替换的原始片段
 * @param decoded 还原后的片段
 * @param kind 替换体例
 * @param mark 三态标记
 */
data class EscapeToken2(
    val source: String,
    val decoded: String,
    val kind: EscapeKind2,
    val mark: EscapeMark2,
)

/**
 * 整份转义 / 反转义回执（只读）。
 *
 * @param source 原始入串
 * @param decoded 还原结果串
 * @param tokens 已命中的替换序列
 * @param invalidSequences 未识别 / 非法序列原文留痕
 * @param mark 三态标记
 */
data class EscapeReport2(
    val source: String,
    val decoded: String,
    val tokens: List<EscapeToken2>,
    val invalidSequences: List<String>,
    val mark: EscapeMark2,
)
