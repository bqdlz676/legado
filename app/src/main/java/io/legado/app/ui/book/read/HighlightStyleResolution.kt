package io.legado.app.ui.book.read

import io.legado.app.help.HighlightStyle
import io.legado.app.help.HighlightStyles

/**
 * 解析上屏高亮样式：保存样式为 null 或空样式时回退到首个可见预设；已配置的非空样式原样保留。
 *
 * 〔来源〕旧实现内联于已下线的 `ReadBookActivity` 高亮菜单动作：读取上次保存的高亮样式，
 * 解析为空时落首个预设，避免空样式渲染出不可见高亮。C4A 选区标注簇（B4-22）高亮创建链路、
 * 以及保留态样式编辑对话框均经本规则解析，不在各处重复写空值兜底。
 *
 * 〔判定口径〕「空样式」复用 [HighlightStyle.isEmpty]：所有装饰通道关闭、无字体 / 字号 /
 * 间距定制即视为空；带任一显式装饰的样式视为已配置，原样返回不被预设覆盖。
 */
internal fun visibleHighlightStyle(style: HighlightStyle?): HighlightStyle =
    style?.takeUnless { it.isEmpty } ?: HighlightStyles.presets.first()
