package io.legado.app.core.tocindex.flat

/**
 * 展平输入章条目（不可变纯数据快照；本包自定义模型，不引用其他 tocindex 子包类型，FQN 隔离）。
 *
 * @param chapterId 确定性章 id：点击回传与展开集合按 id 引用；同一份目录内唯一、不得为空白
 * @param title 标题原文；trim 后为空视为缺标题残行，展平时按占位标题补位，不丢行
 */
data class FlatChapter(
    val chapterId: String,
    val title: String,
)

/**
 * 展平输入卷分组（不可变纯数据快照）。
 *
 * @param volumeId 确定性卷 id；同一份目录内唯一、不得为空白
 * @param title 卷标题原文；空白时按占位标题补位
 * @param chapters 卷内章列表，顺序即原目录顺序；空表表示叶子卷，不可展开
 */
data class FlatVolume(
    val volumeId: String,
    val title: String,
    val chapters: List<FlatChapter>,
)

/**
 * 线性索引行（不可变纯数据；展平函数只读输入，不就地改任何字段）。
 *
 * @param anchorIndex 稳定锚点下标：全量条目（含被折叠隐藏者）前序预算的 0 起始位次；折叠态不漂移，回源用
 * @param entryId 对应卷 / 章 id，点击回传用
 * @param title 展示标题；原始标题空白时为占位标题
 * @param level 原始层级；0 = 卷，1 = 章
 * @param indent 缩进级：层级相对根级的差值，渲染缩进 = indent × 接线层步长
 * @param ordinalInParent 父内位次（1 起始）；卷内章号，根级卷共享虚拟父级
 * @param canExpand 是否存在直接子节点；空章列表的卷不可展开
 * @param expanded 本节点当前是否展开（须同时可展开且 id 在已展开集合内）
 * @param foldedChildCount 被折叠子孙数：未展开卷隐藏章总数；展开态为 0
 * @param foldedRange 折叠区间：未展开卷隐藏章在全量锚点中的半开区间 [start, end)；无折叠为 null
 * @param isLastSibling 是否为其父节点的最后一个直接子级（根级即 roots 末位）
 * @param isLastChapter 是否为可见行序列的末行（全书末章），供面板尾条样式区分
 */
data class FlatRow(
    val anchorIndex: Int,
    val entryId: String,
    val title: String,
    val level: Int,
    val indent: Int,
    val ordinalInParent: Int,
    val canExpand: Boolean,
    val expanded: Boolean,
    val foldedChildCount: Int,
    val foldedRange: IntRange?,
    val isLastSibling: Boolean,
    val isLastChapter: Boolean,
)
