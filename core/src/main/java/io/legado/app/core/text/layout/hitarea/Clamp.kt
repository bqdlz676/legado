package io.legado.app.core.text.layout.hitarea

import kotlin.math.maxOf
import kotlin.math.minOf

/**
 * 边界收束：把扩张后的热区裁回可注入边界内（默认口径为版心内部，不含留白）。
 *
 * 〔为什么必须收束〕热区越过版心压到正文上，点正文会误触批注 / 脚注；
 * 收束只切越界部分，保留边界内的可点面积。
 */
object Clamp {

    /**
     * 收束结果：目标、收束后矩形、状态。
     *
     * [HitStatus.VANISHED] 时矩形宽高为 0，调用方必须丢弃，不得再喂给仲裁。
     */
    data class Result(
        val target: Target,
        val rect: HitRect,
        val status: HitStatus,
    )

    /**
     * @param rect 扩张后的热区矩形。
     * @param bound 可注入边界（版心矩形）；由接线层按当前页版心注入。
     * @param target 原目标，VANISHED 时随结果带回以便记录原 id。
     */
    fun clamp(rect: HitRect, bound: HitRect, target: Target): Result {
        val left = maxOf(rect.x, bound.x)
        val top = maxOf(rect.y, bound.y)
        val right = minOf(rect.x + rect.width, bound.x + bound.width)
        val bottom = minOf(rect.y + rect.height, bound.y + bound.height)
        val w = right - left
        val h = bottom - top

        // 收束后为 0 或负面积：宁可不点也不给 0 面积热区，丢弃并保留原 id 备查。
        if (w <= 0f || h <= 0f) {
            return Result(target, HitRect(left, top, 0f, 0f), HitStatus.VANISHED)
        }

        val clipped = left > rect.x + EPSILON || top > rect.y + EPSILON ||
            right < rect.x + rect.width - EPSILON || bottom < rect.y + rect.height - EPSILON
        val kept = HitRect(left, top, w, h)
        return Result(target, kept, if (clipped) HitStatus.CLIPPED else HitStatus.VALID)
    }

    /** 边界比较容差：浮点抖动不算越界收束。 */
    private const val EPSILON: Float = 1e-5f
}
