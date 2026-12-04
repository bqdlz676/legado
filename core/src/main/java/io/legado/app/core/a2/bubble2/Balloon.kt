package io.legado.app.core.a2.bubble2

/** 锚点四向：气泡相对目标点落在哪一侧，尾角从该侧反向指向目标。 */
enum class AnchorSide {
    /** 气泡落在目标下方，尾角朝上指目标。 */
    BELOW,

    /** 气泡落在目标上方，尾角朝下指目标。 */
    ABOVE,

    /** 气泡落在目标右侧，尾角朝左指目标。 */
    RIGHT,

    /** 气泡落在目标左侧，尾角朝右指目标。 */
    LEFT,
}

/**
 * 锚点定位结果快照。
 *
 * @param side 最终朝向；本层只夹紧坐标、不做空间翻转，朝向沿用调用方所选
 * @param x 气泡左上 x，视口内夹紧后的落点
 * @param y 气泡左上 y，视口内夹紧后的落点
 * @param width 气泡宽；负宽回夹 0，避免外溢尺寸
 * @param height 气泡高；负高回夹 0
 * @param clamped 理想位置有任一坐标越出视口边界、被夹紧回视口内
 */
data class BalloonPlacement(
    val side: AnchorSide,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val clamped: Boolean,
)

/** 气泡锚点定位器：按首选朝向摆位，再把整枚气泡夹紧到视口内。 */
object Balloon {

    /**
     * 计算一枚气泡在视口中的落点。
     *
     * 理想位置：BELOW 贴目标正下方、ABOVE 贴目标正上方、RIGHT 贴目标正右、LEFT 贴目标正左，
     * 横向或纵向按气泡半幅居中；夹紧只收坐标、不改朝向。视口比气泡窄/矮时气泡贴回原点
     * 并标 clamped，不允许出现负坐标或越出右/下边界的落点。
     */
    fun place(
        viewportW: Double,
        viewportH: Double,
        targetX: Double,
        targetY: Double,
        width: Double,
        height: Double,
        side: AnchorSide,
    ): BalloonPlacement {
        val safeW = width.coerceAtLeast(0.0)
        val safeH = height.coerceAtLeast(0.0)
        val idealX: Double
        val idealY: Double
        when (side) {
            AnchorSide.BELOW -> {
                idealX = targetX - safeW / 2.0
                idealY = targetY
            }
            AnchorSide.ABOVE -> {
                idealX = targetX - safeW / 2.0
                idealY = targetY - safeH
            }
            AnchorSide.RIGHT -> {
                idealX = targetX
                idealY = targetY - safeH / 2.0
            }
            AnchorSide.LEFT -> {
                idealX = targetX - safeW
                idealY = targetY - safeH / 2.0
            }
        }
        val safeViewportW = viewportW.coerceAtLeast(0.0)
        val safeViewportH = viewportH.coerceAtLeast(0.0)
        val maxX = (safeViewportW - safeW).coerceAtLeast(0.0)
        val maxY = (safeViewportH - safeH).coerceAtLeast(0.0)
        val clampedX = idealX.coerceIn(0.0, maxX)
        val clampedY = idealY.coerceIn(0.0, maxY)
        val clamped = clampedX != idealX || clampedY != idealY
        return BalloonPlacement(
            side = side,
            x = clampedX,
            y = clampedY,
            width = safeW,
            height = safeH,
            clamped = clamped,
        )
    }
}
