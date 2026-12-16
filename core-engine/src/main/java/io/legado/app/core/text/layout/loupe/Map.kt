package io.legado.app.core.text.layout.loupe

import kotlin.math.abs
import kotlin.math.max

/**
 * 坐标反映射裁决痕。
 *
 * 〔口径〕屏幕 ↔ 内容两向往返误差在容差内标 [EXACT]；超差标 [DRIFT] 并带回误差量；
 * 坐标落在镜框外直接返 null，不做镜框外推。
 */
enum class MapStatus {

    /** 往返误差 ≤ 容差，可逆落位可用。 */
    EXACT,

    /** 往返误差超容差；误差量记在 [MappedPoint.errorPx]。 */
    DRIFT,

    /** 坐标在镜框外；本件返 null，由上层按未命中处理。 */
    OUTSIDE,
}

/**
 * 映射结果：落点坐标（内容空间或屏幕空间）+ 裁决痕 + 往返误差（px）。
 */
data class MappedPoint(
    val x: Float,
    val y: Float,
    val status: MapStatus,
    val errorPx: Float,
)

/**
 * 屏幕坐标 ↔ 放大区内容坐标反映射：纯代数换算，不读排版结果、不做命中拾取。
 *
 * 〔锚点口径〕镜框底边中点即「以手指为中心的底点」：屏幕上它正对手指落点，
 * 内容空间里它对应手指按着的原字。两个方向都绕同一锚点换算，保证互为逆映射。
 *
 * 〔换算式〕
 *  - 屏幕 → 内容：content = (screen − anchor) / zoom
 *  - 内容 → 屏幕：screen = anchor + content × zoom
 *
 * 〔纯度承诺〕无 IO、无 clock；镜框外返 null，不向镜框外补造坐标。
 */
object Map {

    /** 默认往返容差（px）：半个字以内，松手落位不偏字。 */
    const val DEFAULT_TOLERANCE_PX: Float = 0.5f

    /**
     * 屏幕坐标映射到放大区内容坐标。
     *
     * @param lens 镜片规格（取倍率）。
     * @param rect 翻转定位后的镜框矩形。
     * @param screenX 屏幕落点 x（px）。
     * @param screenY 屏幕落点 y（px）。
     * @param tolerancePx 可注入往返容差（px），默认 [DEFAULT_TOLERANCE_PX]。
     * @return 内容坐标结果；镜框外返 null。
     */
    fun mapToContent(
        lens: Lens,
        rect: LensRect,
        screenX: Float,
        screenY: Float,
        tolerancePx: Float = DEFAULT_TOLERANCE_PX,
    ): MappedPoint? {
        if (lens.zoom <= 0f || !rect.contains(screenX, screenY)) return null

        val anchorX = rect.centerX
        val anchorY = rect.bottom
        val contentX = (screenX - anchorX) / lens.zoom
        val contentY = (screenY - anchorY) / lens.zoom

        val backX = anchorX + contentX * lens.zoom
        val backY = anchorY + contentY * lens.zoom
        val error = max(abs(backX - screenX), abs(backY - screenY))
        val status = if (error <= tolerancePx) MapStatus.EXACT else MapStatus.DRIFT
        return MappedPoint(contentX, contentY, status, error)
    }

    /**
     * 放大区内容坐标映射回屏幕坐标（[mapToContent] 的逆映射）。
     *
     * @param lens 镜片规格（取倍率）。
     * @param rect 翻转定位后的镜框矩形。
     * @param contentX 内容空间 x（相对锚点，px）。
     * @param contentY 内容空间 y（相对锚点，px）。
     * @param tolerancePx 可注入往返容差（px），默认 [DEFAULT_TOLERANCE_PX]。
     * @return 屏幕坐标结果；映回镜框外返 null。
     */
    fun mapToScreen(
        lens: Lens,
        rect: LensRect,
        contentX: Float,
        contentY: Float,
        tolerancePx: Float = DEFAULT_TOLERANCE_PX,
    ): MappedPoint? {
        if (lens.zoom <= 0f) return null

        val anchorX = rect.centerX
        val anchorY = rect.bottom
        val screenX = anchorX + contentX * lens.zoom
        val screenY = anchorY + contentY * lens.zoom
        if (!rect.contains(screenX, screenY)) return null

        val backContentX = (screenX - anchorX) / lens.zoom
        val backContentY = (screenY - anchorY) / lens.zoom
        val error = max(abs(backContentX - contentX), abs(backContentY - contentY))
        val status = if (error <= tolerancePx) MapStatus.EXACT else MapStatus.DRIFT
        return MappedPoint(screenX, screenY, status, error)
    }
}
