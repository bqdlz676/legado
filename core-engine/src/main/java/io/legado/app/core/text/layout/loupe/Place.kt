package io.legado.app.core.text.layout.loupe

/**
 * 镜框矩形：纯屏幕几何，宽高由镜片规格给定，坐标为左上原点。
 *
 * 〔为什么自载矩形〕core 纯净不许引 android.graphics.RectF；定位 / 翻转 / 反映射
 * 三件共用同一矩形口径，避免各处各算一份 right/bottom。
 */
data class LensRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    /** 右沿 x 坐标（不含）。 */
    val right: Float get() = x + w

    /** 底沿 y 坐标（不含）。 */
    val bottom: Float get() = y + h

    /** 水平中心 x。 */
    val centerX: Float get() = x + w / 2f

    /** 垂直中心 y。 */
    val centerY: Float get() = y + h / 2f

    /** 点是否落在镜框内（含边沿）；镜框外不做外推。 */
    fun contains(sx: Float, sy: Float): Boolean =
        sx >= x && sx <= right && sy >= y && sy <= bottom
}

/**
 * 定位裁决痕：手指落点可用即按指定位；落点非有限退回页面中心。
 */
enum class PlaceStatus {

    /** 按手指上方定位成功。 */
    OK,

    /** 手指坐标非有限，镜框退回页面中心。 */
    RECENTERED,
}

/**
 * 定位结果：镜框矩形 + 裁决痕。
 */
data class PlacedLens(
    val rect: LensRect,
    val status: PlaceStatus,
)

/**
 * 镜框定位器：纯几何裁决，只决定镜框浮在哪，不绘制、不跟踪手势轨迹。
 *
 * 〔落点口径〕默认浮在手指上方 [Lens.fingerGapPx] 处，水平居中于手指；
 * 镜框底边恒在手指之上（bottom = fingerY − gap），镜框不遮手指本身。
 * 靠近页面上下沿导致的越界不归本件，交 [Flip] 边缘翻转。
 */
object Place {

    /** 底边不遮手指的判定容差（px）：浮点累计误差内视为贴间隙线。 */
    private const val PLACE_EPSILON: Float = 1e-3f

    /**
     * 按手指落点定镜框。
     *
     * @param lens 镜片规格（尺寸、间隙、页面尺寸已定）。
     * @param fingerX 手指落点 x（屏幕 px）；非有限退回页面中心。
     * @param fingerY 手指落点 y（屏幕 px）；非有限退回页面中心。
     */
    fun place(lens: Lens, fingerX: Float, fingerY: Float): PlacedLens {
        if (!fingerX.isFinite() || !fingerY.isFinite()) {
            val pw = if (lens.pageW.isFinite()) lens.pageW else 0f
            val ph = if (lens.pageH.isFinite()) lens.pageH else 0f
            val rect = LensRect(
                x = pw / 2f - lens.lensW / 2f,
                y = ph / 2f - lens.lensH / 2f,
                w = lens.lensW,
                h = lens.lensH,
            )
            return PlacedLens(rect, PlaceStatus.RECENTERED)
        }

        val rect = LensRect(
            x = fingerX - lens.lensW / 2f,
            y = fingerY - lens.fingerGapPx - lens.lensH,
            w = lens.lensW,
            h = lens.lensH,
        )
        // 不变量：底边 ≤ 手指 − 间隙 + 容差；本件按等式布置，越顶归 Flip，不回压遮指。
        check(rect.bottom <= fingerY - lens.fingerGapPx + PLACE_EPSILON)
        return PlacedLens(rect, PlaceStatus.OK)
    }
}
