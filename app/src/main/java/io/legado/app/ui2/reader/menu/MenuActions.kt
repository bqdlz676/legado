package io.legado.app.ui2.reader.menu

/**
 * 各页签条目文案表：只给展示标签，动作绑定由渲染层按下标回连，
 * 本对象不持有回调、不读皮肤，纯函数可单测。
 *
 * 每档 4–6 条：少于 4 条页签过空、多于 6 条首屏排不下；新增页签必须在此补全分支，
 * 禁止落到 else 兜底返回空表。
 */
object MenuActions {

    /** 返回 [tab] 对应的条目标签列表；四个页签全分支覆盖。 */
    fun itemsFor(tab: MenuTab): List<String> = when (tab) {
        MenuTab.Theme -> listOf(
            "绢帛墨金",
            "宣纸米白",
            "夜读墨黑",
            "青灯松烟",
            "朱砂暖红",
        )
        MenuTab.Font -> listOf(
            "字号",
            "行高",
            "字重",
            "行距",
            "字体",
        )
        MenuTab.Chapter -> listOf(
            "目录",
            "上一章",
            "下一章",
            "章节进度",
            "跳转章节",
        )
        MenuTab.Settings -> listOf(
            "翻页方式",
            "亮度",
            "朗读",
            "排版",
            "关于",
        )
    }
}
