package io.legado.app.core.readingdeepen.widow

/**
 * 孤行裁决回执：新行表 + 留痕 + 前后字数画像；不可变。
 *
 * 为什么前后字数同时记：挤压是搬字不是删字，回执自带守恒对照，上层不必翻原文再算一遍；
 * 任一路径（成功 / 失败 / 非法）都填两份计数，不留未核对的缺口。
 */
data class WidowReport(
    val lines: List<String>,
    val traces: List<WidowTrace>,
    val charCountBefore: Int,
    val charCountAfter: Int,
    val squeezed: Boolean,
    val invalid: Boolean,
    val recordedAtMs: Long,
) {
    /** 字数总量是否守恒；挤压前后必须相等。 */
    val charCountPreserved: Boolean get() = charCountBefore == charCountAfter
}
