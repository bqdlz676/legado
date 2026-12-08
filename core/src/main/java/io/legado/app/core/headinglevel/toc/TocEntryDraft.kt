package io.legado.app.core.headinglevel.toc

// 目录草稿条目：纯数据载体，与样式/绘制解耦，供目录层按层级组装跳转列表
data class TocEntryDraft(
    val title: String, // 已剥离编号前缀的纯标题；剥离后为空时已回退原串
    val level: Int,    // 归一/配额后的层级，0 表示前置后置
    val offset: Int    // 跳转偏移，与 HeadingNode.offset 对齐
)
