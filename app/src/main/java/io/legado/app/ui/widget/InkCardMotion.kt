package io.legado.app.ui.widget

import android.view.MotionEvent
import android.view.View
import io.legado.app.help.config.AppConfig

/**
 * 落文 · 墨卡手感
 *
 * 按下时整张卡片向读者前倾 4.5°，抬起时带回弹地正回去。
 * 不用 Material 的 elevation / ripple，只有一点点绕 Y 轴的旋转。
 *
 * 关 3D（[AppConfig.no3D]）时：不设 cameraDistance、不跑绕 Y 轴前倾，卡片保持平面；
 * 按压的 2D 缩放反馈（0.985）属平面手感、非 3D，照常保留。
 * 方法签名与返回值均不变，调用方契约不受影响。
 */
object InkCardMotion {

    private val threeDDisabled: Boolean get() = AppConfig.no3D

    fun down(view: View) {
        val disabled = threeDDisabled
        if (!disabled) {
            view.cameraDistance = 9600f * view.resources.displayMetrics.density
        }
        view.animate().apply {
            if (!disabled) rotationY(4.5f)
            scaleX(0.985f)
            scaleY(0.985f)
            setDuration(InkDur.MICRO)
            setInterpolator(InkEase.pageTurn)
            start()
        }
    }

    fun up(view: View) {
        view.animate()
            .rotationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(InkDur.CARD)
            .setInterpolator(InkEase.spring)
            .start()
    }

    fun touch(view: View, event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(view)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> up(view)
        }
    }

    /** 首次绑定时卡片从下方浮入，按顺位错开 */
    fun reveal(view: View, index: Int) {
        if (view.tag == java.lang.Boolean.TRUE) return
        view.tag = java.lang.Boolean.TRUE
        val d = view.resources.displayMetrics.density
        view.alpha = 0f
        view.translationY = 26f * d
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay((index.coerceAtMost(8) * 45).toLong())
            .setDuration(InkDur.CARD)
            .setInterpolator(InkEase.cardReveal)
            .start()
    }
}
