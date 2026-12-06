package io.legado.app.core.reading.state.menu

/** 菜单弹出方位：选区下方 / 选区上方。 */
enum class AnchorSide {
    /** 落在选区下方。 */
    BELOW,

    /** 翻到选区上方。 */
    ABOVE
}

/** 选区矩形（像素，纯数值，不绑平台 Rect）。 */
data class SelectRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    /** 矩形底边 y 坐标。 */
    val bottom: Int get() = y + height
}

/** 锚点结果：方位 + 菜单左上落点 + 是否发生上下翻转。 */
data class AnchorResult(
    val side: AnchorSide,
    val anchorX: Int,
    val anchorY: Int,
    val flipped: Boolean,
)

/**
 * 菜单锚点：由选区矩形推顶部 / 底部弹出位；越出可视区翻转，仍放不下则钳到视口边。
 *
 * 〔口径〕
 * - 优先 BELOW：落点 y = 选区底 + gap；超出视口底则翻 ABOVE：y = 选区顶 - gap - 菜单高。
 * - ABOVE 仍放不下（选区顶不足菜单高）时钳到视口顶 y=0，方位记 ABOVE。
 * - 横向：锚点取选区水平居中；菜单宽 ≥ 视口宽时左对齐 x=0，否则钳在 [0, viewportW - menuW]。
 * - 负尺寸按 0 兜底；纯数值计算，不读平台布局。
 */
object MenuAnchor {

    fun anchor(
        rect: SelectRect,
        viewportW: Int,
        viewportH: Int,
        menuWidth: Int,
        menuHeight: Int,
        gap: Int = DEFAULT_GAP,
    ): AnchorResult {
        val vw = viewportW.coerceAtLeast(0)
        val vh = viewportH.coerceAtLeast(0)
        val mw = menuWidth.coerceAtLeast(0)
        val mh = menuHeight.coerceAtLeast(0)
        val g = gap.coerceAtLeast(0)

        val belowY = rect.bottom + g
        val fitBelow = belowY + mh <= vh

        val side: AnchorSide
        val y: Int
        val flipped: Boolean
        if (fitBelow) {
            side = AnchorSide.BELOW
            y = belowY
            flipped = false
        } else {
            side = AnchorSide.ABOVE
            val aboveY = rect.y - g - mh
            flipped = true
            y = if (aboveY >= 0) aboveY else 0
        }

        val centerX = rect.x + rect.width / 2
        val rawX = centerX - mw / 2
        val x = when {
            mw >= vw -> 0
            else -> rawX.coerceIn(0, vw - mw)
        }

        return AnchorResult(side, x, y, flipped)
    }

    private const val DEFAULT_GAP = 8
}
