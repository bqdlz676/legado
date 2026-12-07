package io.legado.app.core.articlediff.hunk

/**
 * 合并后的差异区间：一段连续同类别的差异块。
 *
 * 为什么区间用左闭右开序号：与两侧原稿序号对齐，接线层可直接按区间回源；
 * 无该侧内容时起止均为 -1，不抛越界。
 *
 * @property kind 区间类别，见 [HunkKind]。
 * @property leftStart 左侧起始序号（0 起，左闭右开）；左侧无内容为 -1。
 * @property leftEnd 左侧结束序号（左闭右开）；左侧无内容为 -1。
 * @property rightStart 右侧起始序号；右侧无内容为 -1。
 * @property rightEnd 右侧结束序号；右侧无内容为 -1。
 * @property leftTexts 区间内左侧段落原文清单。
 * @property rightTexts 区间内右侧段落原文清单。
 */
data class Hunk(
    val kind: HunkKind,
    val leftStart: Int,
    val leftEnd: Int,
    val rightStart: Int,
    val rightEnd: Int,
    val leftTexts: List<String>,
    val rightTexts: List<String>,
)
