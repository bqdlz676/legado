package io.legado.app.ui.main

import io.legado.app.core.map3d.terrain.LodTier
import io.legado.app.core.map3d.terrain.TerrainBudget
import io.legado.app.core.terrain.TerrariumLayer
import io.legado.app.core.terrain.TerrariumTile
import io.legado.app.core.terrain.TerrariumTileRef
import io.legado.app.core.terrain.TerrariumTiles
import io.legado.app.core.terrain.TerrainLod
import io.legado.app.core.terrain.TerrainSampler
import io.legado.app.help.data.DataAssets
import io.legado.app.ui.map.crossing.water.WaterOverlay

/**
 * 设备算力档位：只决定网格细分密度与预算档位，不削减晕渲 / 隆起 / 辉光等视觉效果。
 * 为什么分档：同一份 DEM 在低配机上不能靠砍效果换帧率，只能把网格步长调粗，让三角形数
 * 落在预算内；效果口径高低档一致。
 */
enum class TerrainDeviceTier {
    /** 高配：细网格，近档预算。 */
    HIGH,

    /** 标配：中网格，中档预算。 */
    MID,

    /** 低配：粗网格，远档预算。 */
    LOW,
}

/**
 * 3D 地形 DEM 来源 · app 侧薄适配（ui/main 独占）。
 *
 * 分工：core 侧 [TerrainSampler] 是纯 JVM 采样内核，只吃注入的瓦片装载端口，不读盘、不联网；
 * 本件把装载端口接到仓内打包的 Terrarium 高程瓦片（assets 金字塔，离线可用），并收口档位 /
 * 预算 / 补丁半宽等 app 侧决策。core 内部实现一行不改。
 *
 * 瓦片口径：`TerrariumTiles.resolvePath` 给出相对 assets 的路径；读取走全 App 唯一数据资产
 * 入口 [DataAssets.readBytes]（数据包优先、内置 assets 回落、缺件返 null）；解码走
 * [TerrariumTiles.decode]，不可解返 null，由采样器逐级回父级顶片顶替。
 *
 * 战役层口径：传入战役 slug 时装载端口先取 `TerrariumLayer.BATTLE` 战役局部片（z9/z10，
 * 按 slug 分子目录），缺片回落 `WORLD` 全球金字塔；与采样器内部父级顶替链叠加成双保险。
 *
 * 线程口径：装载端口是同步 lambda，被采样器在采样当下调用；本文件不持有协程作用域，解码与
 * 网格装配一律在渲染层的后台调度上跑，不在主线程读 assets。
 */
object TerrainDemSource {

    /** 内存瓦片缓存上限（片）：整补丁网格通常只命中 1–4 片，余量留给相邻父级顶片与战役片。 */
    private const val TILE_CACHE_CAP: Int = 12

    /** LRU 瓦片缓存：访问序 LinkedHashMap，超上限摘最久未用；key = "层:战役:z/x/y"。 */
    private val tileCache = object : LinkedHashMap<String, TerrariumTile>(TILE_CACHE_CAP, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TerrariumTile>?): Boolean =
            size > TILE_CACHE_CAP
    }

    /**
     * 瓦片装载端口：按 (z, x, y) 取解码瓦片；缺件 / 解码失败返 null。
     * 为什么返 null 而不是造空片：采样器内部有逐级回父级顶替链，null 触发降级顶替；
     * 整片链都缺才记缺失计数并返 0f，由渲染层判「无真实高程」回落二维沙盘。
     */
    private fun loader(campaignId: String?): (Int, Int, Int) -> TerrariumTile? = loader@{ z, x, y ->
        val slug = campaignId?.trim().orEmpty()
        if (slug.isNotEmpty()) {
            val battle = load(TerrariumTileRef(TerrariumLayer.BATTLE, z, x, y, slug))
            if (battle != null) return@loader battle
        }
        load(TerrariumTileRef(TerrariumLayer.WORLD, z, x, y))
    }

    /** 单片装载：路径解析 → 资产读取 → 解码；缺件 / 不可解返 null，不抛穿透。 */
    private fun load(ref: TerrariumTileRef): TerrariumTile? {
        val bytes = runCatching { DataAssets.readBytes(TerrariumTiles.resolvePath(ref)) }.getOrNull()
            ?: return null
        val tile = runCatching { TerrariumTiles.decode(bytes, ref.z, ref.x, ref.y) }.getOrNull()
            ?: return null
        synchronized(tileCache) { tileCache[cacheKey(ref)] = tile }
        return tile
    }

    /** 装配采样器：每次取独立实例，计数互不污染；瓦片缓存跨实例复用。 */
    fun sampler(campaignId: String? = null): TerrainSampler = TerrainSampler(loader(campaignId))

    /**
     * 水系叠层挂点：读取器实例由 crossing/water 包装配；本件只挂接缝，不持有数据 / 解析口径。
     * 与采样器同源：视图经此接缝取水系快照，读取缺件 / 异常在 water 包内降级兜底。
     */
    fun waterOverlay(): WaterOverlay = WaterOverlay

    /**
     * 设备档位双闸：CPU 核数 + 屏幕短边 dp。
     * 非有限 / 读不到回落 [TerrainDeviceTier.MID] 保守档；档位只影响细分，不影响效果有无。
     */
    fun deviceTier(shortSideDp: Float): TerrainDeviceTier {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val side = if (shortSideDp.isFinite()) shortSideDp.coerceAtLeast(0f) else 320f
        return when {
            cores >= 8 && side >= 380f -> TerrainDeviceTier.HIGH
            cores >= 4 && side >= 300f -> TerrainDeviceTier.MID
            else -> TerrainDeviceTier.LOW
        }
    }

    /** 档位 → 初始网格边点数（格数 = steps²）；只调密度，不删晕渲 / 隆起。 */
    fun gridSteps(tier: TerrainDeviceTier): Int = when (tier) {
        TerrainDeviceTier.HIGH -> 40
        TerrainDeviceTier.MID -> 28
        TerrainDeviceTier.LOW -> 18
    }

    /** 档位 → 预算档位（近 / 中 / 远格数预算档），对接 map3d [TerrainBudget]。 */
    fun budgetTier(tier: TerrainDeviceTier): LodTier = when (tier) {
        TerrainDeviceTier.HIGH -> LodTier.NEAR
        TerrainDeviceTier.MID -> LodTier.MID
        TerrainDeviceTier.LOW -> LodTier.FAR
    }

    /** 预算表默认实例：近 4096 / 中 2048 / 远 1024 格（core 口径，不在 app 侧另造表）。 */
    fun budget(): TerrainBudget = TerrainBudget.DEFAULT

    /**
     * 补丁半宽（度）：按点位缩放档定视野。
     * world 分支 zoom 5 取宽视野；点位高倍 zoom 8 取近场补丁；面 / 色块 zoom 6 取中视野。
     */
    fun patchHalfDeg(zoom: Int): Double = when {
        zoom >= 8 -> 1.5
        zoom >= 6 -> 4.0
        else -> 12.0
    }

    /** 补丁半径 → 采样层级：走 core.terrain [TerrainLod] 距离分级，app 侧不自造档位。 */
    fun sampleZoom(patchHalfDeg: Double): Int {
        val radiusKm = patchHalfDeg * METERS_PER_DEG / 1000.0
        return TerrainLod.pickZoom(radiusKm)
    }

    /**
     * 战役局部片采样层级：battle 金字塔 z9/z10 为战役近场高成片，不走全球 z2–z8 分级；
     * 选 z10 取最高成片，缺片由采样器逐级回 z9 父片，再回落 WORLD 全球片。
     */
    fun battleZoom(): Int = BATTLE_SAMPLE_ZOOM

    private fun cacheKey(ref: TerrariumTileRef): String =
        "${ref.layer}:${ref.campaign ?: "_"}:${ref.z}/${ref.x}/${ref.y}"

    companion object {
        /** 一纬度弧长（米）：111.32km，补丁半径换算用（对齐 TerrainSampler 口径）。 */
        private const val METERS_PER_DEG: Double = 111_320.0

        /** 战役局部片采样层级：battle 金字塔最高成片 z10（z9 为父级顶替片）。 */
        private const val BATTLE_SAMPLE_ZOOM: Int = 10
    }
}
