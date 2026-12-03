package io.legado.app.core.text.layout.hitarea

import kotlin.math.abs
import kotlin.math.minOf

/**
 * 热区扩张：把字形边界向四周扩到最小可点边长，同时钳住最大扩张比。
 *
 * 〔为什么向四周均匀外扩〕手指落点有 8~12px 误差，按字形边界判定会「点上了没反应」；
 * 以原中心为锚均匀放大，视觉上目标落在哪，可点区就围绕哪，不发生锚点漂移。
 */
object Expand {

    /** 默认最小可点边长：48px，通行触控目标尺寸下限。 */
    const val DEFAULT_MIN_TOUCH_PX: Float = 48f

    /** 默认最大扩张比：扩张后边长不得超过视觉尺寸的 3 倍，防止两个小字热区大到盖住整段。 */
    const val DEFAULT_MAX_RATIO: Float = 3f

    /**
     * 扩张结果：目标、扩张后矩形、状态、实际边长扩张倍数。
     *
     * @param ratio 扩张后较短边相对原较短边的倍数；ALREADY 记 1，INVALID / DISABLED 记 0。
     */
    data class Result(
        val target: Target,
        val rect: HitRect,
        val status: HitStatus,
        val ratio: Float,
    )

    /**
     * @param target 待扩张目标；宽高 ≤0 或禁用先判出，不进入扩张。
     * @param minTouchPx 最小可点边长；≤0 或非有限时回落 [DEFAULT_MIN_TOUCH_PX]。
     * @param maxRatio 最大扩张比；≤0 或非有限时回落 [DEFAULT_MAX_RATIO]。
     */
    fun expand(
        target: Target,
        minTouchPx: Float = DEFAULT_MIN_TOUCH_PX,
        maxRatio: Float = DEFAULT_MAX_RATIO,
    ): Result {
        if (target.isInvalid) {
            return Result(target, target.rect, HitStatus.INVALID, 0f)
        }
        if (!target.enabled) {
            return Result(target, target.rect, HitStatus.DISABLED, 0f)
        }

        val touch = if (minTouchPx.isFinite() && minTouchPx > 0f) minTouchPx else DEFAULT_MIN_TOUCH_PX
        val ratioCap = if (maxRatio.isFinite() && maxRatio > 0f) maxRatio else DEFAULT_MAX_RATIO

        val w = target.rect.width
        val h = target.rect.height
        val shortest = minOf(w, h)
        if (shortest >= touch) {
            return Result(target, target.rect, HitStatus.ALREADY, 1f)
        }

        val wanted = touch / shortest
        val scale = minOf(wanted, ratioCap)
        val nw = w * scale
        val nh = h * scale
        val cx = target.rect.centerX
        val cy = target.rect.centerY
        val expanded = HitRect(cx - nw / 2f, cy - nh / 2f, nw, nh)

        // 中心不变是硬不变量：锚点漂移会让相邻目标错位叠压，仲裁距离口径随之失真。
        check(abs(expanded.centerX - cx) <= 1e-5f && abs(expanded.centerY - cy) <= 1e-5f) {
            "扩张后中心点漂移：${target.id}"
        }

        val status = if (wanted > ratioCap) HitStatus.CAPPED else HitStatus.VALID
        return Result(target, expanded, status, scale)
    }
}
