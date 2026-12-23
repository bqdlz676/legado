package io.legado.app.ui.book.read.ink

/**
 * 高亮动作菜单条目（点中已有高亮 / 新建后弹出）。
 *
 * 对照旧 `showHighlightActionMenu` 五项（旧 `ReadBookActivity.kt:1553-1559`）：
 * 样式 / 批注 / 生成规则 / 复制 / 删除。
 */
enum class InkHighlightAction {

    /** 样式：打开样式编辑，回写 `ReadBook.updateHighlightStyle`。 */
    STYLE,

    /** 批注：编辑摘录 + 备注，回写 `ReadBook.updateHighlight`。 */
    NOTE,

    /** 生成规则：以摘录为 pattern 建规则（规则簇接线，本枚举保留条目位）。 */
    CREATE_RULE,

    /** 复制：摘录入剪贴板。 */
    COPY,

    /** 分享：走既有 sharecard 分享卡链路生成 / 发送摘录卡片。 */
    SHARE,

    /** 删除：`ReadBook.removeHighlight`。 */
    DELETE,
}
