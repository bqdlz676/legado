package io.legado.app.core.articlediff.align

/**
 * 对齐结果单条：两侧段落按 LCS 配成一对，或某侧独有的一条。
 *
 * 为什么用不可变 data class：对齐是纯计算产物，接线层只读不就地改；
 * 序号与原文同时留存，便于回源到两侧原稿逐字核对。
 *
 * @property leftIndex 左侧原序号（0 起）；左侧无此段时为 -1。
 * @property rightIndex 右侧原序号（0 起）；右侧无此段时为 -1。
 * @property leftText 左侧段落原文；左侧无此段时为空串。
 * @property rightText 右侧段落原文；右侧无此段时为空串。
 * @property matched 是否两侧段落逐字相等（LCS 命中）。
 * @property truncated 本条是否因超长段截断保护被截到上限（见 [ArticleAligner.MAX_PARAGRAPH_CHARS]）。
 */
data class AlignPair(
    val leftIndex: Int,
    val rightIndex: Int,
    val leftText: String,
    val rightText: String,
    val matched: Boolean,
    val truncated: Boolean,
)
