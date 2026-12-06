package io.legado.app.core.tagboard.tree

/**
 * 一条待归并的原始标签路径（树归并包输入模型，纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载原始字段；空白折叠、别名收敛、层级拆分、去重、截断、成环
 * 检测都在 [TagTreeMerger] 内完成，本类不做任何加工，便于上游按条目逐条落库后喂入。
 *
 * @param originalIndex 在原始序列中的下标；空白剔除 / 过深留痕都凭它回源，重排后不许丢
 * @param rawPath 标签路径串，段间以 `/` 分隔；`null` 或纯半角 / 全角空白在归并时剔入留痕、不占位
 */
data class TagInput(
    val originalIndex: Int,
    val rawPath: String?,
)
