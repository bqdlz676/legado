package io.legado.app.core.a2.trunc2

/**
 * trunc2 截断省略内核模型（包内自声明，不跨包引用）。
 *
 * 三态口径：
 * - [PLAIN] 正常：宽度预算内截断，边界选择与省略号占位均无兜底。
 * - [ASSUMED] 推定：词边界模式下词内无空格可落，回退到字边界，结论按推定可用。
 * - [CLAMPED] 钳制：预算不足仍强制保留首段 / 省略号，结果越出目标宽度。
 * - [INVALID] 非法：负预算、空文本、省略号本身宽过预算且不允许越界。
 */
enum class TruncMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 截断边界体例。
 *
 * [WORD] 优先在空白处落刀；[CHAR] 在码点边界落刀；[NONE] 未触发截断。
 */
enum class Boundary2 { WORD, CHAR, NONE }

/**
 * 截断回执（只读）。
 *
 * @param text 原始文本
 * @param kept 保留前缀（不含省略号）
 * @param ellipsis 实际占位的省略号；未截断时为空串
 * @param totalWidth 原文显示宽度
 * @param keptWidth 保留前缀显示宽度
 * @param boundary 实际落刀边界
 * @param mark 三态标记
 * @param nonTruncatable 是否落在不可截断处（无断点 / 首字即超预算 / 省略号放不下）
 */
data class TruncResult2(
    val text: String,
    val kept: String,
    val ellipsis: String,
    val totalWidth: Int,
    val keptWidth: Int,
    val boundary: Boundary2,
    val mark: TruncMark2,
    val nonTruncatable: Boolean,
)
