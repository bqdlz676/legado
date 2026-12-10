package io.legado.app.core.headinglevel.level

// 层级节点：探测/归一/配额/目录草稿之间传递的统一载体，标题保留原始串以便回溯与去编号
data class HeadingNode(
    val index: Int,        // 原文顺序序号，便于定位回源，不参与层级计算
    val rawTitle: String,  // 未去编号的原始标题，避免剥离前缀后信息丢失
    val level: Int,        // 层级：0=前置/后置，1..4=正文层级，-1=未知待归一
    val offset: Int        // 标题在正文中的偏移，供目录跳转使用
)
