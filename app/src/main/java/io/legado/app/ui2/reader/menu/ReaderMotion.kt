package io.legado.app.ui2.reader.menu

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween

/**
 * 阅读菜单与书页入场动效档。
 *
 * 时长写死不读皮肤 `motion` 预算：菜单滑入是固定节奏 240ms，书页淡入只做淡入不做位移动画，
 * 避免翻页时页面滑移与卷曲层抢视觉；系统 reduced 动效由外层调用方把时长归 0，本对象不持状态。
 *
 * 为何不用 material 动效 API：本仓未引入 material3，这里只取 compose 基础动画原语
 * （fade / slide + tween），不拉入整套 material 动效依赖。
 */
object ReaderMotion {

    /** 菜单滑入时长（ms）。 */
    const val MENU_SLIDE_MS = 240

    /** 书页淡入时长（ms）；短于菜单滑入，翻页先落内容再浮菜单。 */
    private const val PAGE_ENTER_MS = 180

    /** 菜单入场：240ms 淡入并自下 1/6 屏高处滑入。 */
    fun menuEnter(): EnterTransition =
        fadeIn(tween(MENU_SLIDE_MS)) +
            slideInVertically(tween(MENU_SLIDE_MS)) { fullHeight -> fullHeight / 6 }

    /** 书页入场：只做淡入，不带位移，留给卷曲 / 隆起层做几何动画。 */
    fun pageEnter(): EnterTransition = fadeIn(tween(PAGE_ENTER_MS))
}
