package io.legado.app.core.a2.inlinefmt2

/**
 * 内联标记三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：标记成对、嵌套深度未越界、无交叉嵌套。
 * - [ASSUMED] 推定：标记贴边 / 残段按主口径推定保留文本。
 * - [CLAMPED] 钳制：嵌套深度超过上限，内层标记降级为普通文本。
 * - [INVALID] 非法：标记未闭合、不同种类标记交叉嵌套。
 */
enum class InlineMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 内联节点种类；[PLAIN] 为无标记的普通文本段。 */
enum class InlineKind2 { PLAIN, BOLD, ITALIC, CODE, DEL }

/**
 * 内联节点回执（只读）。
 *
 * @param kind 节点种类
 * @param text 节点文本（不含标记字形）
 * @param start 文本起始下标（含）
 * @param end 文本结束下标（不含）；未闭合时取到原文末尾
 * @param children 内层节点；普通段为空
 * @param mark 三态标记
 * @param reason 非法 / 兜底原因留痕；正常态为 null
 */
data class InlineNode2(
    val kind: InlineKind2,
    val text: String,
    val start: Int,
    val end: Int,
    val children: List<InlineNode2>,
    val mark: InlineMark2,
    val reason: String?,
)

/**
 * 内联解析文档回执（只读）。
 *
 * @param nodes 顶层节点列表
 * @param unclosedCount 未闭合标记个数
 * @param crossNestedCount 交叉嵌套对数
 * @param depthClampedCount 因深度越界降级的内层标记个数
 * @param mark 文档级三态标记
 */
data class InlineDoc2(
    val nodes: List<InlineNode2>,
    val unclosedCount: Int,
    val crossNestedCount: Int,
    val depthClampedCount: Int,
    val mark: InlineMark2,
)
