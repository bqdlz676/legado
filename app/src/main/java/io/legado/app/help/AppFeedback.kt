package io.legado.app.help

import android.content.Context
import android.os.SystemClock
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.utils.toastOnUi

/**
 * 统一「提示 + 音效」出口（W-371）。
 *
 * 职责：成功 / 失败两类反馈在本件收口一次——先按仓内主路径 [Context.toastOnUi] 显示提示，
 * 再经 [InkSoundPool] 播对应短音；静音 / 仅关键档由音效池自身裁决闸收口，本件不重复判档。
 *
 * 边界：
 * - [context] 为 null 直接返回，不崩；文案空白（null / 空串 / 纯空白）既不弹提示也不播音效。
 * - 同类反馈节流：同一类别在 [SFX_THROTTLE_MS] 内多次调用只响一次，避免连续提示叠加音效风暴；
 *   提示文案不节流，仍按 toast 主路径逐条展示。
 * - 本件不新建第二套 Toast 封装：显示口径沿用 [Context.toastOnUi]，只在其外补音效收口。
 */
object AppFeedback {

    /** 同类音效节流窗口（ms）；窗口内重复调用只播首响。 */
    private const val SFX_THROTTLE_MS = 800L

    @Volatile
    private var lastSuccessAt: Long = 0L

    @Volatile
    private var lastFailureAt: Long = 0L

    /** 成功反馈：显示提示 + 成功音（[SfxAssetKeys.SFX_SUCCESS]）。 */
    fun success(context: Context?, msg: CharSequence?) {
        if (context == null || msg.isNullOrBlank()) return
        context.toastOnUi(msg)
        val now = SystemClock.elapsedRealtime()
        if (now - lastSuccessAt < SFX_THROTTLE_MS) return
        lastSuccessAt = now
        InkSoundPool.play(SfxAssetKeys.SFX_SUCCESS)
    }

    /** 失败反馈：显示提示 + 失败音（[SfxAssetKeys.SFX_ERROR]）。 */
    fun failure(context: Context?, msg: CharSequence?) {
        if (context == null || msg.isNullOrBlank()) return
        context.toastOnUi(msg)
        val now = SystemClock.elapsedRealtime()
        if (now - lastFailureAt < SFX_THROTTLE_MS) return
        lastFailureAt = now
        InkSoundPool.play(SfxAssetKeys.SFX_ERROR)
    }
}
