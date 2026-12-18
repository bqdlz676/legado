package io.legado.app.ui.map.sandbox

import kotlin.math.abs

/**
 * 捏合缩放锚定手指中心的补偿结果。
 *
 * @param eastKm 应加到相机 pan 上的东西向增量（公里，东为正）；加完手指下那一点保持不动。
 * @param northKm 应加到相机 pan 上的南北向增量（公里，北为正）；加完手指下那一点保持不动。
 * @param effectiveFactor 钳制后的有效缩放倍数（钳后距离 / 原距离），不是手指给的原始倍数。
 * @param clamped 是否触发过钳制（距离上下限或 40 公里补偿位移上限）。
 */
data class ZoomAnchorCorrection(
    val eastKm: Double,
    val northKm: Double,
    val effectiveFactor: Double,
    val clamped: Boolean,
)

/**
 * 捏合缩放锚点换算（纯数学件：纯 JVM、不碰渲染、不碰相机类）。
 *
 * 地面点相对相机焦点的偏移 g = 屏幕偏移 / 换算率；缩放倍数 f 生效后要让该点回到原位，
 * 需要把焦点朝该点平移 Δ = g × (1 − f_有效)。f_有效 必须是「钳制后的距离 / 原距离」，
 * 若用手指给的原始倍数补偿，拉到上下限时画面会继续漂。
 */
object SandboxZoomAnchor {

    // 单次补偿位移绝对值上限（公里）：防极端缩放手势把镜头甩飞。
    private const val MAX_CORRECTION_KM = 40.0

    /**
     * 计算锚点补偿量。
     *
     * @param focalDxPx 手指中点相对屏幕中心的横向偏移（px，右为正）。
     * @param focalDyPx 手指中点相对屏幕中心的纵向偏移（px，屏幕 y 向下为正）。
     * @param pxPerKmEast 当前东西向换算率（px/公里）。
     * @param pxPerKmNorth 当前南北向换算率（px/公里）。
     * @param currentDistance 当前相机距离（公里）。
     * @param rawFactor 手指给的原始捏合倍数。
     */
    fun correction(
        focalDxPx: Float,
        focalDyPx: Float,
        pxPerKmEast: Double,
        pxPerKmNorth: Double,
        currentDistance: Double,
        rawFactor: Double,
    ): ZoomAnchorCorrection {
        // 越界与异常：换算率 <=0、非有限值、距离 <=0、倍数 <=0 或非有限 → 零补偿、不动画面；
        // 不抛异常、不返回 NaN。这里集中拦截，保证后面所有除法都在合法区间内。
        if (!currentDistance.isFinite() || currentDistance <= 0.0) return zeroCorrection()
        if (!rawFactor.isFinite() || rawFactor <= 0.0) return zeroCorrection()
        if (!pxPerKmEast.isFinite() || pxPerKmEast <= 0.0) return zeroCorrection()
        if (!pxPerKmNorth.isFinite() || pxPerKmNorth <= 0.0) return zeroCorrection()

        // 有效倍数：目标距离先按上下限钳制，再除以原距离。
        // 到上下限后若仍用原始倍数补偿，画面会持续漂移，这是最常见的实现坑。
        val rawTarget = currentDistance * rawFactor
        val target = rawTarget.coerceIn(
            SandboxConfig.CAMERA_MIN_DISTANCE,
            SandboxConfig.CAMERA_MAX_DISTANCE,
        )
        val effectiveFactor = target / currentDistance
        val clampedByDistance = target != rawTarget

        // 屏幕偏移 / 换算率。pan 在本投影里是屏幕轴平移（panX = −panEastKm·scale、
        // panY = −panNorthKm·scale，scale 各向同性），所以南北轴与东西轴同一符号口径，不取负；
        // 取负会让纵向补偿反向（缩放时手指下的点往反方向跑）。按投影公式推演：
        // ΔE = dx·(1−f)/scale、ΔN = dy·(1−f)/scale，与 yaw / tilt 无关。
        val gEast = focalDxPx / pxPerKmEast
        val gNorth = focalDyPx / pxPerKmNorth

        // 补偿量：Δ = g × (1 − 有效倍数)。返回值是「应加到相机 pan 上的增量」，
        // 加完手指下那一点保持不动。
        var eastKm = gEast * (1.0 - effectiveFactor)
        var northKm = gNorth * (1.0 - effectiveFactor)

        // 结果兜底：算出的位移非有限时归 0，杜绝 NaN 漏到壳层。
        if (!eastKm.isFinite()) eastKm = 0.0
        if (!northKm.isFinite()) northKm = 0.0

        // 单次补偿位移上限 40 公里：超出即夹紧并把 clamped 置真。
        var clamped = clampedByDistance
        if (abs(eastKm) > MAX_CORRECTION_KM) {
            eastKm = eastKm.coerceIn(-MAX_CORRECTION_KM, MAX_CORRECTION_KM)
            clamped = true
        }
        if (abs(northKm) > MAX_CORRECTION_KM) {
            northKm = northKm.coerceIn(-MAX_CORRECTION_KM, MAX_CORRECTION_KM)
            clamped = true
        }

        return ZoomAnchorCorrection(eastKm, northKm, effectiveFactor, clamped)
    }

    /**
     * 便利入口：把补偿量加到现有 pan 上，只做加法，方便壳层直接用。
     * 返回新的 (panEastKm, panNorthKm)，不改入参。
     */
    fun applyToPan(
        panEastKm: Double,
        panNorthKm: Double,
        corr: ZoomAnchorCorrection,
    ): Pair<Double, Double> =
        Pair(panEastKm + corr.eastKm, panNorthKm + corr.northKm)

    // 零补偿兜底：有效倍数记 1.0（不缩放），clamped 记真表示输入被拦截。
    private fun zeroCorrection(): ZoomAnchorCorrection =
        ZoomAnchorCorrection(0.0, 0.0, 1.0, true)
}
