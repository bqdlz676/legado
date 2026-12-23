package io.legado.app.ui2.reader.menu

/**
 * 阅读菜单页签：主题 / 字体 / 目录 / 设置。
 *
 * 顺序固定对应底部四段导航；新增页签时同步补 [MenuActions.itemsFor] 全分支。
 */
enum class MenuTab { Theme, Font, Chapter, Settings }

/**
 * 阅读菜单显隐与页签状态。状态不可变，变更一律走 [toggle] / [show] / [hide] 返回新副本，
 * 便于 Compose 状态比对与回放测试。
 *
 * @property visible 菜单是否展开；收起时页签保留，下次展开回到原页签。
 * @property tab 当前激活页签。
 */
data class ReaderMenuState(
    val visible: Boolean,
    val tab: MenuTab,
) {

    /** 展开 ↔ 收起切换；页签不变。 */
    fun toggle(): ReaderMenuState = copy(visible = !visible)

    /** 展开并切到指定页签；用于侧键 / 目录入口直达。 */
    fun show(tab: MenuTab): ReaderMenuState = copy(visible = true, tab = tab)

    /** 收起菜单；页签保留不重置。 */
    fun hide(): ReaderMenuState = copy(visible = false)

    companion object {

        /** 初始态：收起，停在主题页签。 */
        val Closed = ReaderMenuState(visible = false, tab = MenuTab.Theme)
    }
}
