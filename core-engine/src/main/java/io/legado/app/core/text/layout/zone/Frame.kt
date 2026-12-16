package io.legado.app.core.text.layout.zone

/**
 * 四边距（px，版心坐标系，y 轴向下）。
 *
 * @property left 左边距。
 * @property top 上边距（天头）。
 * @property right 右边距。
 * @property bottom 下边距（地脚）。
 */
data class Margins(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/**
 * 版心矩形（不可变纯数据）：由页尺寸与四边距算出的文字落地区。
 * 本件只算矩形与留痕标记，不持有 Canvas、不画线。
 *
 * 〔等式口径〕非空版心恒满足 左 + 宽 + 右 = 页宽、上 + 高 + 下 = 页高；宽高由页尺寸减
 * 两傍距派生，不另填自相矛盾的宽值。空版心是兜底回执，不参与等式对账。
 *
 * 〔兜底口径〕
 *  - 负边距钳 0 并标 [clamped]：负边距会把版心推出纸面，先收回到 0。
 *  - 两傍距和超页宽 / 天地距和超页高，或页尺寸非正：判 [invalid] 返空版心——宁可空也不出负宽负高。
 *  - 版心宽或高低于可注入下限 [DEFAULT_MIN_AREA_PX]：标 [tooNarrow] 但保留，小屏兜底不丢内容。
 */
data class Frame(
    val pageW: Int,
    val pageH: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val width: Int,
    val height: Int,
    val invalid: Boolean,
    val clamped: Boolean,
    val tooNarrow: Boolean,
) {

    /** 空版心：非法或宽高 ≤0，不参与命中与切分。 */
    val empty: Boolean get() = invalid || width <= 0 || height <= 0

    companion object {
        /** 可注入下限：宽或高低于此值视为窄版心，仍保留供小屏兜底。 */
        const val DEFAULT_MIN_AREA_PX: Int = 40

        /**
         * 由页尺寸与四边距算版心：负边距先钳 0，超页尺寸返空版心，窄版心保留并留痕。
         */
        fun frame(
            pageW: Int,
            pageH: Int,
            margins: Margins,
            minAreaPx: Int = DEFAULT_MIN_AREA_PX,
        ): Frame {
            val clamped = margins.left < 0 || margins.top < 0 || margins.right < 0 || margins.bottom < 0
            val safeLeft = margins.left.coerceAtLeast(0)
            val safeTop = margins.top.coerceAtLeast(0)
            val safeRight = margins.right.coerceAtLeast(0)
            val safeBottom = margins.bottom.coerceAtLeast(0)

            val overWidth = safeLeft + safeRight > pageW
            val overHeight = safeTop + safeBottom > pageH
            if (pageW <= 0 || pageH <= 0 || overWidth || overHeight) {
                return Frame(
                    pageW = pageW,
                    pageH = pageH,
                    left = 0,
                    top = 0,
                    right = 0,
                    bottom = 0,
                    width = 0,
                    height = 0,
                    invalid = true,
                    clamped = clamped,
                    tooNarrow = false,
                )
            }

            val width = pageW - safeLeft - safeRight
            val height = pageH - safeTop - safeBottom
            val tooNarrow = width < minAreaPx || height < minAreaPx
            return Frame(
                pageW = pageW,
                pageH = pageH,
                left = safeLeft,
                top = safeTop,
                right = safeRight,
                bottom = safeBottom,
                width = width,
                height = height,
                invalid = false,
                clamped = clamped,
                tooNarrow = tooNarrow,
            )
        }
    }
}
