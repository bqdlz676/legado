package io.legado.app.core.a2.selmatch2

/**
 * 选择器匹配三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：选择器解析与节点命中均无兜底情形。
 * - [ASSUMED] 推定：复合选择器含可忽略残段，按主口径推定匹配。
 * - [CLAMPED] 钳制：特异性三元组越界计数夹回非负区间。
 * - [INVALID] 非法：选择器为空、复合段字形残缺等不可匹配口径。
 */
enum class SelMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 不匹配原因标注；[NONE] 表示命中。 */
enum class SelReason2 {
    NONE,
    SELECTOR_EMPTY,
    COMPOUND_INVALID,
    NO_TAG_MATCH,
    NO_ID_MATCH,
    NO_CLASS_MATCH,
    NO_ANCESTOR_MATCH,
}

/**
 * 单个复合选择器回执：标签 + 类列表 + ID（均可选，至少留一项）。
 *
 * @param tag 标签名（小写）；不限定标签时为 null
 * @param id 元素 ID；不限定时为 null
 * @param classes 类名列表（小写，按出现顺序）
 * @param raw 复合段原始文本
 * @param mark 三态标记
 */
data class SelCompound2(
    val tag: String?,
    val id: String?,
    val classes: List<String>,
    val raw: String,
    val mark: SelMark2,
)

/**
 * 待匹配节点（只读，父链用于后代组合回溯）。
 *
 * @param tag 标签名
 * @param id 元素 ID；无则 null
 * @param classes 类名列表
 * @param parent 父节点；根节点为 null
 */
data class SelNode2(
    val tag: String,
    val id: String?,
    val classes: List<String>,
    val parent: SelNode2?,
)

/**
 * 匹配回执（只读）。
 *
 * @param matched 是否命中
 * @param specificity 特异性三元组（ID 数 / 类数 / 标签数）
 * @param parts 解析后的复合段列表
 * @param reason 不匹配原因；命中为 [SelReason2.NONE]
 * @param mark 三态标记
 */
data class SelMatchResult2(
    val matched: Boolean,
    val specificity: SelSpecTriple2,
    val parts: List<SelCompound2>,
    val reason: SelReason2,
    val mark: SelMark2,
)
