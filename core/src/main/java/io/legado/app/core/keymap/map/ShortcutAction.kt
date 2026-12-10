package io.legado.app.core.keymap.map

/**
 * 可被快捷键触发的动作枚举；顺序即默认报告顺序，新增动作需在此追加。
 */
enum class ShortcutAction {
    NEXT_PAGE,   // 下一页
    PREV_PAGE,   // 上一页
    TOC,         // 目录
    BOOKMARK,    // 书签
    SEARCH,      // 搜索
    THEME,       // 主题
    NIGHT,       // 夜间模式
    MENU         // 菜单
}
