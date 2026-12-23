package io.legado.app.ui2.detail.skeleton

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween

/**
 * 详情页入场 / 退场动效档：淡入 + 竖向滑入，退场对称淡出 + 竖向滑出。
 *
 * 时长写死 [DURATION_MS]（240ms），不读皮肤 `motion` 预算——本档是详情页切换的固定节奏，
 * 弹簧刚度 / 阻尼另由按钮按压回弹处的 `SkinMotion` 接管，呼吸循环由骨架层自管。
 *
 * 为何不走 material 动效 API：本仓未引入 material3，也不依赖 material motion 包；
 * 这里只用 compose 基础动画原语（fade / slide + tween），避免为一档转场拉入整套 material 动效依赖。
 * 系统 reduced 动效由外层 `AnimatedVisibility` 调用方判零时长，本对象不持有皮肤状态。
 */
object DetailMotion {

    /** 详情页转场固定时长（ms）。 */
    private const val DURATION_MS = 240

    /** 入场：240ms 内淡入，并从下方 1/4 屏高位置滑入。 */
    fun enter(): EnterTransition =
        fadeIn(tween(DURATION_MS)) +
            slideInVertically(tween(DURATION_MS)) { fullHeight -> fullHeight / 4 }

    /** 退场：240ms 内淡出，并向下滑出 1/4 屏高位置。 */
    fun exit(): ExitTransition =
        fadeOut(tween(DURATION_MS)) +
            slideOutVertically(tween(DURATION_MS)) { fullHeight -> fullHeight / 4 }
}
