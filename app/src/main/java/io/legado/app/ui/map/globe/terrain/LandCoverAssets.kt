package io.legado.app.ui.map.globe.terrain

import android.content.res.AssetManager

/**
 * 覆盖图资产装配薄壳（切片-17 / 审计 17-4）：读 assets 覆盖 PNG 字节交 [LandCoverPngDecoder]
 * 解码；缺件 / 损坏 / 尺寸不符返 null，由 [LandCoverSampler] 回退程序化 fbm，不抛穿透、不留空白。
 */
object LandCoverAssets {

    /** 资产相对路径（相对 assets/ 根，无前缀 `assets/`）。 */
    const val ASSET_PATH: String = "map/terrain/landcover_512.png"

    /** 覆盖图分辨率（与 [LandCoverSampler.SIZE] 绑定）。 */
    const val SIZE: Int = LandCoverSampler.SIZE

    /** 解码栅格；null 表示缺件或解码失败，调用方走兜底源。assets 为 null 直接返 null。 */
    fun loadPixels(assets: AssetManager?): IntArray? {
        if (assets == null) return null
        return runCatching {
            assets.open(ASSET_PATH).use { stream ->
                LandCoverPngDecoder.decode(stream.readBytes())
            }
        }.getOrNull()?.takeIf { it.size == SIZE * SIZE }
    }
}
