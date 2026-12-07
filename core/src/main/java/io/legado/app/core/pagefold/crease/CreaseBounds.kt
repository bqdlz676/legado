package io.legado.app.core.pagefold.crease

/**
 * 折痕越界收口回执。
 *
 * @property x 收口后 x，恒在 [0, pageWidth]（非法页面时记 0）
 * @property y 收口后 y，恒在 [0, pageHeight]（非法页面时记 0）
 * @property inside 原始点本就在页面矩形内
 * @property valid 页面尺寸与点是否成立；false 时坐标不可用
 * @property clamped 原坐标任一维越界、已被夹回页边
 */
data class BoundPoint(
    val x: Double,
    val y: Double,
    val inside: Boolean,
    val valid: Boolean,
    val clamped: Boolean,
)

/**
 * 折痕不越页界：把采样点钳回页面矩形 [0,width]×[0,height]。
 *
 * 〔为什么需要本件〕手势外推或贝塞尔隆起都可能把控制点带出页边；折痕一旦越界，渲染
 * 会把折面贴到页外背景上。成形前由本件统一收口，越界点贴边而不是剔除（贴边仍可成形）。
 *
 * 〔规则〕
 * - 页面宽 / 高非正或非有限：[valid]=false，不产可用坐标（无页面参照不能钳制）。
 * - 点坐标非有限：[valid]=false。
 * - 合法页面下，x/y 分别夹进 [0,width]、[0,height]；两维都在界内标 [inside]。
 *
 * 〔纯度承诺〕纯函数；无 IO、无 clock、无随机。
 */
object CreaseBounds {

    /**
     * 钳制单点到页面矩形。
     *
     * @param point 待收口折痕点
     * @param pageWidth 页面宽（>0）
     * @param pageHeight 页面高（>0）
     */
    fun clamp(point: CreasePoint, pageWidth: Double, pageHeight: Double): BoundPoint {
        val pageFinite = pageWidth.isFinite() && pageHeight.isFinite() &&
            pageWidth > 0.0 && pageHeight > 0.0
        if (!pageFinite || !point.isFinite()) {
            // 页面或点本身脏：不出半成品坐标，交上层回退到默认折痕。
            return BoundPoint(0.0, 0.0, inside = false, valid = false, clamped = false)
        }
        val inX = point.x >= 0.0 && point.x <= pageWidth
        val inY = point.y >= 0.0 && point.y <= pageHeight
        val x = point.x.coerceIn(0.0, pageWidth)
        val y = point.y.coerceIn(0.0, pageHeight)
        return BoundPoint(
            x = x,
            y = y,
            inside = inX && inY,
            valid = true,
            clamped = !(inX && inY),
        )
    }
}
