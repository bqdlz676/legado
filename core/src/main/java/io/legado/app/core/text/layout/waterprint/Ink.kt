package io.legado.app.core.text.layout.waterprint

/** 纹样深浅方向：只定颜色倾向，不回写透明度。 */
enum class InkTone {

    /** 浅色纸配深纹。 */
    DARK_ON_LIGHT,

    /** 深色纸配浅纹。 */
    LIGHT_ON_DARK,
}

/**
 * 定调结果（不可变纯数据）。
 *
 * @property tile 原纹样单元；alpha 原样保留，深浅翻转不动透明度。
 * @property tone 深浅方向。
 * @property invisible alpha 为 0：纹样不可见，直接返回不参与合成。
 */
data class InkedTile(
    val tile: Tile,
    val tone: InkTone,
    val invisible: Boolean,
)

/**
 * 纸面深浅定调：浅色纸用深纹、深色纸用浅纹。
 *
 * 〔翻转口径〕darkPaper 只翻颜色方向，不翻 alpha；透明度由纹样与避让层决定。
 * 〔零透明度口径〕alpha 为 0 标 [InkedTile.invisible] 直接返回，避免上层为不可见格
 * 继续算着色。
 */
object Ink {

    /**
     * 定纹样深浅方向。
     *
     * @param tile 纹样单元。
     * @param darkPaper 是否深色纸；true 出浅纹，false 出深纹。
     */
    fun ink(tile: Tile, darkPaper: Boolean): InkedTile {
        val tone = if (darkPaper) InkTone.LIGHT_ON_DARK else InkTone.DARK_ON_LIGHT
        val invisible = tile.alpha <= 0f
        return InkedTile(tile = tile, tone = tone, invisible = invisible)
    }
}
