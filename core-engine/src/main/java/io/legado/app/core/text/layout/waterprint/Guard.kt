package io.legado.app.core.text.layout.waterprint

/**
 * 正文矩形：左上原点 + 宽高，相对页半平面坐标。
 *
 * 〔为什么本件自声明〕core 纯净口径下不引用兄弟包矩形类型；宽或高 ≤0 视为退化矩形，
 * 不参与避让命中。
 */
data class TextRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

/**
 * 避让后的单个纹样格。
 *
 * @property alpha 压后透明度；未命中正文为纹样原 alpha。
 * @property suppressed 落在正文矩形内被压暗。
 * @property hidden 纹样被正文矩形完全覆盖。
 * @property leaked 压制后仍高于可达下限（含请求下限越界被回抬）。
 */
data class GuardedSlot(
    val x: Float,
    val y: Float,
    val alpha: Float,
    val suppressed: Boolean,
    val hidden: Boolean,
    val leaked: Boolean,
)

/**
 * 整页避让结果（不可变纯数据）。
 *
 * @property slots 逐格避让结果，顺序与输入格点一致。
 * @property floorAlpha 可达下限（钳到 [0,1]）。
 * @property noText 正文矩形为空：纹样原样返回，未做压制。
 * @property leakedCount 压不住的格数。
 * @property hiddenCount 被正文完全覆盖的格数。
 * @property suppressedCount 被压暗但未完全覆盖的格数。
 */
data class GuardResult(
    val slots: List<GuardedSlot>,
    val floorAlpha: Float,
    val noText: Boolean,
    val leakedCount: Int,
    val hiddenCount: Int,
    val suppressedCount: Int,
)

/**
 * 正文避让：落在正文矩形内的纹样压到下限以下，完全覆盖的格隐藏。
 *
 * 〔避让口径〕只压透明度、不挪纹样位置；正文区由上层切版给定矩形。退化矩形（宽 / 高 ≤0）
 * 不参与命中，避免零面积框误压一片纹样。
 * 〔泄漏口径〕压后仍高于下限记 [GuardedSlot.leaked]；请求下限越界（<0 / >1 / NaN）
 * 被回抬到合法区间时，视为压制未达原请求，命中格一并记 leaked 留痕。
 */
object Guard {

    /** 缺省透明度下限：再淡不得抢字，默认 0.06。 */
    const val DEFAULT_FLOOR_ALPHA: Float = 0.06f

    /**
     * 逐格避让。
     *
     * @param tile 纹样单元（取其宽高与原 alpha）。
     * @param origins 平铺格点，来自 [Tiling.tiles]。
     * @param textRects 正文矩形列表；为空原样返回并标 noText。
     * @param floorAlpha 透明度下限；越 [0,1] 钳制。
     */
    fun guard(
        tile: Tile,
        origins: List<TileOrigin>,
        textRects: List<TextRect>,
        floorAlpha: Float = DEFAULT_FLOOR_ALPHA,
    ): GuardResult {
        val floorInvalid = floorAlpha.isNaN() || floorAlpha < 0f || floorAlpha > 1f
        val floor = floorAlpha.coerceIn(0f, 1f)

        if (textRects.isEmpty()) {
            val slots = origins.map { o ->
                GuardedSlot(o.x, o.y, tile.alpha, suppressed = false, hidden = false, leaked = false)
            }
            return GuardResult(
                slots = slots,
                floorAlpha = floor,
                noText = true,
                leakedCount = 0,
                hiddenCount = 0,
                suppressedCount = 0,
            )
        }

        var leaked = 0
        var hidden = 0
        var suppressed = 0
        val slots = origins.map { o ->
            val tileRect = TextRect(o.x, o.y, tile.widthPx, tile.heightPx)
            val covered = textRects.any { it.contains(tileRect) }
            val hit = !covered && textRects.any { it.overlaps(tileRect) }

            when {
                covered -> {
                    hidden += 1
                    GuardedSlot(
                        x = o.x,
                        y = o.y,
                        alpha = 0f,
                        suppressed = true,
                        hidden = true,
                        leaked = false,
                    )
                }
                hit -> {
                    val target = minOf(tile.alpha, floor)
                    val isLeaked = floorInvalid || target > floor
                    if (isLeaked) leaked += 1
                    suppressed += 1
                    GuardedSlot(
                        x = o.x,
                        y = o.y,
                        alpha = target,
                        suppressed = true,
                        hidden = false,
                        leaked = isLeaked,
                    )
                }
                else -> GuardedSlot(
                    x = o.x,
                    y = o.y,
                    alpha = tile.alpha,
                    suppressed = false,
                    hidden = false,
                    leaked = false,
                )
            }
        }

        return GuardResult(
            slots = slots,
            floorAlpha = floor,
            noText = false,
            leakedCount = leaked,
            hiddenCount = hidden,
            suppressedCount = suppressed,
        )
    }

    /** 完全包含：本矩形包住另一矩形四边；退化矩形不判包含。 */
    private fun TextRect.contains(other: TextRect): Boolean =
        width > 0f && height > 0f &&
            other.width > 0f && other.height > 0f &&
            other.x >= x && other.y >= y &&
            other.x + other.width <= x + width &&
            other.y + other.height <= y + height

    /** 相交判定：AABB 有正面积重叠；退化矩形不判相交。 */
    private fun TextRect.overlaps(other: TextRect): Boolean =
        width > 0f && height > 0f &&
            other.width > 0f && other.height > 0f &&
            other.x < x + width && other.x + other.width > x &&
            other.y < y + height && other.y + other.height > y
}
