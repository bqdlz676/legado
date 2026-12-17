package io.legado.app.ui.map.globe.offline

import android.content.res.AssetManager
import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.terrain.LandCoverPngDecoder

/**
 * 捆绑本地纹理台账（切片 19 / 审计 19-7、19-8）。
 *
 * 三档随包入库的 2K 纹理目录、相对资产路径与期望尺寸在此收口；未列入的种类
 * （高程 / 覆盖 / 矢量 / 星空密度层等）仍走既有程序化 / 种子兜底，旧 fallback 一行不删。
 *
 * 目录侧纯 JVM，不碰 [AssetManager]；字节读取与解码走 [GlobeTextureBundles] 薄壳，
 * 便于离线判定 / 首开预算在 JVM 单测里直断。
 */
object GlobeTextureAssets {

    private data class BundleEntry(val path: String, val width: Int, val height: Int)

    /** 捆绑清单：白天 Blue Marble / 夜景 Black Marble / 云层灰度掩膜。 */
    private val bundled: Map<TextureKind, BundleEntry> = mapOf(
        TextureKind.DAY_SATELLITE to BundleEntry("map/globe/day_blue_marble_2k.png", 2048, 1024),
        TextureKind.NIGHT_CITY to BundleEntry("map/globe/night_black_marble_2k.png", 2048, 1024),
        TextureKind.CLOUDS to BundleEntry("map/globe/clouds_2k.png", 2048, 1024),
    )

    /** 该种类是否有随包捆绑资产（其余种类未捆绑，未命中即走兜底）。 */
    fun hasBundledAsset(kind: TextureKind): Boolean = kind in bundled

    /** 资产相对路径（相对 assets/ 根，无前缀 `assets/`）；未捆绑返 null。 */
    fun assetPath(kind: TextureKind): String? = bundled[kind]?.path

    /** 期望栅格宽（px）；未捆绑返 null。 */
    fun assetWidth(kind: TextureKind): Int? = bundled[kind]?.width

    /** 期望栅格高（px）；未捆绑返 null。 */
    fun assetHeight(kind: TextureKind): Int? = bundled[kind]?.height
}

/**
 * 缓存规划纯函数（不引用 Android 类型，JVM 单测可直断）。
 *
 * 为什么从渲染层抽出来：本地命中判定与首开预算是「决策」，渲染帧只按结论选 pass；
 * 网络 / 台账状态变化时只改入参，绘制代码不散落缓存判断。
 */
object GlobeTextureCachePlan {

    /**
     * 本地捆绑资产是否就位且台账记为真实缓存。
     * @param cached 台账侧是否已记真实纹理（[TextureCache.isRealCached]）。
     */
    fun isLocalCached(kind: TextureKind, cached: Boolean): Boolean =
        GlobeTextureAssets.hasBundledAsset(kind) && cached

    /** 台账直读版：捆绑资产 + 缓存台账同时命中才算本地缓存。 */
    fun isLocalCached(kind: TextureKind, cache: TextureCache): Boolean =
        isLocalCached(kind, cache.isRealCached(kind))

    /**
     * 首开是否在预算内（切片 19：Blue Marble 2K 缓存本地，首次打开 ≤800ms）。
     * 边界口径：800ms 含端点（≤），801ms 即超预算。
     */
    fun firstLoadWithinBudget(elapsedMs: Long): Boolean =
        elapsedMs <= GlobeConfig.FIRST_LOAD_MS
}

/**
 * 捆绑纹理装配薄壳（Android 侧）：读 asset 字节 → 纯 JVM 解码器出栅格。
 *
 * 缺件 / 损坏 / 尺寸不符返 null，调用方保持既有程序化兜底链路，不抛穿透、不留空白态；
 * 解码器复用 [LandCoverPngDecoder]（8-bit 非隔行 RGB / 灰度 / RGBA），云层灰度图亮度即云密度。
 */
object GlobeTextureBundles {

    /** 解码栅格（packed ARGB）；null = 未捆绑 / assets 缺件 / 解码失败 / 尺寸不符。 */
    fun loadPixels(assets: AssetManager?, kind: TextureKind): IntArray? {
        val path = GlobeTextureAssets.assetPath(kind) ?: return null
        val width = GlobeTextureAssets.assetWidth(kind) ?: return null
        val height = GlobeTextureAssets.assetHeight(kind) ?: return null
        if (assets == null) return null
        val bytes = runCatching {
            assets.open(path).use { it.readBytes() }
        }.getOrNull() ?: return null
        return LandCoverPngDecoder.decode(bytes)?.takeIf { it.size == width * height }
    }
}
