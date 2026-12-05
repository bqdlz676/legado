package io.legado.app.core.a2.xmlfrag2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：标签栈平衡、属性抽取与实体展开均无兜底情形。
 * - [ASSUMED] 推定：命中文献实体名未知或实体未闭合，按原文字面保留。
 * - [CLAMPED] 钳制：属性引号到标签尾未闭合，取值夹回标签边界内。
 * - [INVALID] 非法：标签名非法、栈失配、 stray 闭合或文末仍有未闭合标签。
 */
enum class XmlFrag2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单条属性回执。
 *
 * @param name 属性名
 * @param value 解码后属性值（引号已去包裹、实体已展开）
 * @param quoted 原始值是否被成对引号包裹
 * @param mark 三态标记
 */
data class XmlFragAttr2(
    val name: String,
    val value: String,
    val quoted: Boolean,
    val mark: XmlFrag2Mark2,
)

/**
 * 单个标签回执。
 *
 * @param name 标签名（已做合法性标注）
 * @param attrs 属性列表
 * @param selfClosed 是否自闭合（形如 `<br/>`），不进标签栈
 * @param index 标签在片段中的序号（从 0 起）
 * @param mark 三态标记
 */
data class XmlFragTag2(
    val name: String,
    val attrs: List<XmlFragAttr2>,
    val selfClosed: Boolean,
    val index: Int,
    val mark: XmlFrag2Mark2,
)

/**
 * XML 片段回执（只读）。
 *
 * @param tags 标签列表（开闭与自闭合按出现顺序混排）
 * @param textSegments 标签之间的纯文本段（实体已展开），按边界分段保留
 * @param balanced 标签栈是否完全平衡（无未闭合、无失配）
 * @param unclosed 文末仍未闭合的标签名栈（按开栈顺序）
 * @param illegalNesting 非法嵌套 / stray 闭合留痕，每条形如 `open:a close:b`
 * @param mark 三态标记
 */
data class XmlFragFragment2(
    val tags: List<XmlFragTag2>,
    val textSegments: List<String>,
    val balanced: Boolean,
    val unclosed: List<String>,
    val illegalNesting: List<String>,
    val mark: XmlFrag2Mark2,
)
