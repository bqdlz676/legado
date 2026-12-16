package io.legado.app.core.text.layout.folded

/**
 * 单页版心矩形：纯几何，不做绘制、不贴内容。
 *
 * @property x 左沿 x（页槽坐标系）
 * @property y 顶沿 y
 * @property w 版心宽
 * @property h 版心高
 */
data class PageRect(
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
) {
    /** 右沿 x（不含）。 */
    val right: Double get() = x + w

    /** 底沿 y（不含）。 */
    val bottom: Double get() = y + h

    /** 宽或高退化为非正：该页已无版心，上层应剔除。 */
    val empty: Boolean get() = w <= 0.0 || h <= 0.0
}

/**
 * 摊开左右两页版心结果。
 *
 * @property left 左页版心；中缝让出后宽 ≤0 时为 null
 * @property right 右页版心；同上
 * @property clamped 叶序索引 <0 被钳回 0
 * @property vanished 中缝让出后某页版心宽 ≤0，该页已空
 */
data class SpreadResult(
    val left: PageRect?,
    val right: PageRect?,
    val clamped: Boolean,
    val vanished: Boolean,
)

/**
 * 对折摊出版心切分：左页右侧、右页左侧各让半个中缝；两页版心等高。
 *
 * 〔中缝口径〕左页槽 [0, sheetW]，右页槽 [sheetW, 2·sheetW]；折线居 sheetW 处，
 * 半个中缝 gutterW/2 从各自内沿让出，外沿不动。
 *
 * 〔等高不变量〕左右页由同一 sheetH 推导，高度必须相等；两侧都非空时不等即几何口径破了，
 * 直接抛错而不是带偏版心继续排版。
 */
object Spread {

    fun spread(spec: FoldSpec, leafIndex: Int): SpreadResult {
        if (spec.invalid) return SpreadResult(left = null, right = null, clamped = false, vanished = false)

        val clamped = leafIndex < 0
        val halfGutter = spec.gutterW / 2.0

        val left = PageRect(
            x = 0.0,
            y = 0.0,
            w = spec.sheetW - halfGutter,
            h = spec.sheetH,
        )
        val right = PageRect(
            x = spec.sheetW + halfGutter,
            y = 0.0,
            w = spec.sheetW - halfGutter,
            h = spec.sheetH,
        )

        val leftVanished = left.empty
        val rightVanished = right.empty
        if (!leftVanished && !rightVanished) {
            check(left.h == right.h) { "left/right spread heights differ" }
        }

        return SpreadResult(
            left = if (leftVanished) null else left,
            right = if (rightVanished) null else right,
            clamped = clamped,
            vanished = leftVanished || rightVanished,
        )
    }
}
