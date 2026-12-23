package io.legado.app.ui.widget

import android.view.animation.PathInterpolator
import io.legado.app.ui.components.ComponentPalette

/**
 * 落文 · 缓动曲线表
 *
 * 全站只许用这四条，不许再出现 ease-in-out / LinearInterpolator 这类糊弄人的默认值。
 * 曲线值回指单源 [ComponentPalette] 数组，四条各管一类动作，不许混用。
 */
object InkEase {

    /** 卡片浮入：减速入，稳落。看书架卡片 stagger reveal 用这条。 */
    val cardReveal = PathInterpolator(
        ComponentPalette.CARD_ENTER_EASING[0],
        ComponentPalette.CARD_ENTER_EASING[1],
        ComponentPalette.CARD_ENTER_EASING[2],
        ComponentPalette.CARD_ENTER_EASING[3],
    )

    /** 气泡弹入：overshoot 回弹，那一下过冲就是它。 */
    val spring = PathInterpolator(
        ComponentPalette.BUBBLE_EASING[0],
        ComponentPalette.BUBBLE_EASING[1],
        ComponentPalette.BUBBLE_EASING[2],
        ComponentPalette.BUBBLE_EASING[3],
    )

    /** 翻页掀角：匀速掀、急落。 */
    val pageTurn = PathInterpolator(
        ComponentPalette.PAGE_TURN_EASING[0],
        ComponentPalette.PAGE_TURN_EASING[1],
        ComponentPalette.PAGE_TURN_EASING[2],
        ComponentPalette.PAGE_TURN_EASING[3],
    )

    /** 遮罩淡入淡出：对称，不抢戏。 */
    val scrim = PathInterpolator(
        ComponentPalette.MASK_EASING[0],
        ComponentPalette.MASK_EASING[1],
        ComponentPalette.MASK_EASING[2],
        ComponentPalette.MASK_EASING[3],
    )
}

/**
 * 落文 · 时长常数（全局统一，不许各处自造毫秒数）
 */
object InkDur {
    /** 微交互：泛色、按下回弹 */
    val MICRO: Long = ComponentPalette.DURATION_MICRO.toLong()

    /** 卡片 / 气泡 */
    val CARD: Long = ComponentPalette.DURATION_CARD.toLong()

    /** 页面转场 */
    val PAGE: Long = ComponentPalette.DURATION_PAGE.toLong()

    /** 遮罩 */
    val SCRIM: Long = ComponentPalette.DURATION_MASK.toLong()

    /** 启动页整段编排，不拆分 */
    val SPLASH: Long = ComponentPalette.DURATION_BOOT.toLong()
}
