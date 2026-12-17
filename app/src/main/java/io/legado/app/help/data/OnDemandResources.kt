package io.legado.app.help.data

/**
 * 按需下载大资源的可枚举清单（切片 21-7 / 审计缺口 21-7 D 级）。
 *
 * 规格口径（切片-21 第 6 项「包体积 · 按需下载豁免」）：高程图 / 卫星纹理 / 名物库首批数据 /
 * 字体子集等大资源走按需下载通道，不受 25MB 内置上限约束；离线首启不依赖未下载资源，
 * 豁免资源必须有明确下载清单与离线占位，未下载时对应功能有兜底空态，不崩不白屏。
 *
 * 为什么单独成件：旧口径里「哪些大资源可以缺、缺了落什么兜底」散在 globe offline 的
 * [io.legado.app.ui.map.globe.offline.TextureKind] 枚举与各 DataAssets 读取点里，
 * 没有一份可枚举、可单测的总表；数据馆 / 首启判定 / 降级提示各自猜一份，容易把未下载的
 * 大资源算进首启必需集。本件把「清单成员 + 占位口径 + 首启可缺判定」收口成纯 JVM 只读表，
 * 不读盘、不联网、不持有 Android 类型，宿主单测可直接喂 id 断言。
 *
 * 枚举边界：只登记代码里真实存在读取入口的资源（globe offline 种类 + DataAssets 大表 /
 * 高程瓦片）；不编造仓内不存在的资产。体积 0 表示未登记实测体积，不参与体积门禁计算。
 */

/**
 * 离线占位口径：缺件时上层落到哪一类兜底。
 *
 * @param kind 兜底类别键：`PROCEDURAL_*` 程序化源 / `SEED_*` 内置种子源；与 globe offline 的
 *   `FallbackKind` 同名同口径，这里只存字符串键，避免 help 层反向依赖 ui 层枚举。
 * @param label 可读说明：缺件提示 / 降级原因记录复用，不参与匹配判定。
 * @param procedural true = 程序化或内置种子即可成图，无需联网、无需下载；false = 缺件只能退空态。
 */
data class OfflinePlaceholder(
    val kind: String,
    val label: String,
    val procedural: Boolean,
)

/**
 * 一条按需大资源登记。
 *
 * @param id 稳定清单键（小写蛇形），跨进程 / 事件报文复用，不随 UI 文案变。
 * @param title 中文可读名。
 * @param estimatedBytes 登记的预计体积（字节）；0 = 未登记实测体积。
 * @param placeholder 离线占位口径；清单内条目都必须带可落地的兜底。
 * @param entryKey 读取入口键：globe 种类用 [io.legado.app.ui.map.globe.offline.TextureKind] 枚举名；
 *   DataAssets 族用相对 assets 的路径或目录前缀（前缀以 `/` 结尾）。
 * @param domain 数据域：earth / sky / place / terrain，供分域算档与提示分组。
 * @param missable true = 首启非必需，未下载不阻塞核心阅读链路；本清单条目恒为 true。
 */
data class OnDemandResource(
    val id: String,
    val title: String,
    val estimatedBytes: Long,
    val placeholder: OfflinePlaceholder,
    val entryKey: String,
    val domain: String,
    val missable: Boolean = true,
)

/**
 * 按需大资源清单总表与判定口（纯 JVM，只读，无副作用）。
 *
 * 判定口径：
 * - [isMissable]：清单内条目恒为首启可缺；未登记 id 返回 false，不替它判豁免。
 * - [placeholderFor] / [placeholderForEntry]：缺件时按 id 或读取入口键取占位口径；未知键返 null。
 * - [firstStartRequiredIds]：按需大资源一律不进首启必需集，恒返回空集。
 */
object OnDemandResources {

    // ── 占位类别键（与 ui/map/globe/offline/FallbackKind 同名，不反向引枚举）──

    private const val P_TERRAIN = "PROCEDURAL_TERRAIN"
    private const val P_NIGHT_LIGHTS = "PROCEDURAL_NIGHT_LIGHTS"
    private const val P_CLOUD_LAYER = "PROCEDURAL_CLOUD_LAYER"
    private const val P_COVER_BAND = "PROCEDURAL_COVER_BAND"
    private const val P_HEIGHTMAP = "PROCEDURAL_HEIGHTMAP"
    private const val P_STAR_FIELD = "PROCEDURAL_STAR_FIELD"
    private const val P_SEED_PLACE_ATLAS = "SEED_PLACE_ATLAS"
    private const val P_SEED_VECTOR_NONE = "SEED_VECTOR_NONE"
    private const val P_SEED_POWER_SEED = "SEED_POWER_SEED"
    private const val P_SEED_CAMPAIGN_SEED = "SEED_CAMPAIGN_SEED"

    /**
     * 全量可枚举清单。顺序即数据馆 / 降级提示的展示次序；新增条目只在本表追加，不改判定口。
     */
    val catalog: List<OnDemandResource> = listOf(
        // ── globe offline 族：入口键 = TextureKind 枚举名，读取点 OfflineFallback.resolve ──
        OnDemandResource(
            id = "day_satellite",
            title = "Blue Marble 白天卫星纹理（多级金字塔 2K/4K/8K）",
            estimatedBytes = 27_216_225L,
            placeholder = OfflinePlaceholder(P_TERRAIN, "fbm 程序化地形推算海陆 / 高程，画程序化地球", true),
            entryKey = "DAY_SATELLITE",
            domain = "earth",
        ),
        OnDemandResource(
            id = "night_city",
            title = "Black Marble 城市夜景（暗半球叠加）",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_NIGHT_LIGHTS, "种子都城金点点缀暗半球，不依赖夜景贴图", true),
            entryKey = "NIGHT_CITY",
            domain = "earth",
        ),
        OnDemandResource(
            id = "clouds",
            title = "Blue Marble 云层图",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_CLOUD_LAYER, "确定性噪声画薄云壳", true),
            entryKey = "CLOUDS",
            domain = "earth",
        ),
        OnDemandResource(
            id = "landcover",
            title = "Natural Earth / ESA WorldCover 土地覆盖",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_COVER_BAND, "噪声 band 分级覆盖类型", true),
            entryKey = "LANDCOVER",
            domain = "earth",
        ),
        OnDemandResource(
            id = "elevation",
            title = "SRTM30 全球高程",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_HEIGHTMAP, "fbm 高程代替 SRTM", true),
            entryKey = "ELEVATION",
            domain = "earth",
        ),
        OnDemandResource(
            id = "sky_density_l9",
            title = "Tycho-2 密度层 9 等（按需下载，不入库）",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_STAR_FIELD, "程序化均匀球面星场兜底", true),
            entryKey = "SKY_DENSITY_L9",
            domain = "sky",
        ),
        OnDemandResource(
            id = "sky_density_l11",
            title = "Tycho-2 密度层 11.5 等（按需下载，不入库）",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_STAR_FIELD, "程序化均匀球面星场兜底", true),
            entryKey = "SKY_DENSITY_L11",
            domain = "sky",
        ),
        OnDemandResource(
            id = "label_atlas",
            title = "地名 atlas（CHGIS + Pleiades + Wikidata）",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_SEED_PLACE_ATLAS, "内置种子地名 atlas 兜底", true),
            entryKey = "LABEL_ATLAS",
            domain = "earth",
        ),
        OnDemandResource(
            id = "river_vector",
            title = "Natural Earth 河流矢量",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_SEED_VECTOR_NONE, "无河流矢量时不画河流 pass，其余照常", true),
            entryKey = "RIVER_VECTOR",
            domain = "earth",
        ),
        OnDemandResource(
            id = "power_vector",
            title = "CHGIS + Natural Earth 历史疆界",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_SEED_POWER_SEED, "内置 12 套种子势力多边形兜底", true),
            entryKey = "POWER_VECTOR",
            domain = "earth",
        ),
        OnDemandResource(
            id = "campaign_routes",
            title = "战役路线 / 推演战役 JSON",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_SEED_CAMPAIGN_SEED, "内置 6 场种子战役兜底", true),
            entryKey = "CAMPAIGN_ROUTES",
            domain = "earth",
        ),
        // ── DataAssets 族：入口键 = assets 相对路径 / 目录前缀，读取点 DataAssets.readText / readBytes ──
        OnDemandResource(
            id = "world_places_merged",
            title = "世界地名合并表（现代城邑参考层）",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_SEED_PLACE_ATLAS, "缺件时空索引 + 内置种子地名，不崩不空白", true),
            entryKey = "map/modern/world_places_merged.tsv",
            domain = "place",
        ),
        OnDemandResource(
            id = "terrain_dem_world",
            title = "Terrarium 全球高程瓦片金字塔",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_HEIGHTMAP, "采样器逐级回父级顶片，整片链缺则回落二维沙盘", true),
            entryKey = "map/heightmaps/world/",
            domain = "terrain",
        ),
        OnDemandResource(
            id = "terrain_dem_battle",
            title = "Terrarium 战役局部高程片",
            estimatedBytes = 0L,
            placeholder = OfflinePlaceholder(P_HEIGHTMAP, "战役片缺件回落全球金字塔，再由 fbm 高程顶替", true),
            entryKey = "map/heightmaps/battle/",
            domain = "terrain",
        ),
    )

    /** id → 条目；构造期去重由单测守，运行时按首条命中。 */
    private val byId: Map<String, OnDemandResource> = catalog.associateBy { it.id }

    /** 精确入口键 → 条目（TextureKind 名 / 完整 assets 路径）。 */
    private val byEntryKey: Map<String, OnDemandResource> = catalog.associateBy { it.entryKey }

    /** 按稳定清单键取条目；未登记返 null。 */
    fun get(id: String): OnDemandResource? = byId[id]

    /** 是否首启可缺：清单内条目恒 true；未登记 id 返 false（不替未登记资源判豁免）。 */
    fun isMissable(id: String): Boolean = byId[id]?.missable == true

    /** 按清单键取离线占位口径；未登记返 null。 */
    fun placeholderFor(id: String): OfflinePlaceholder? = byId[id]?.placeholder

    /** 按读取入口键精确反查；未登记返 null。 */
    fun byEntryKey(entryKey: String): OnDemandResource? = byEntryKey[entryKey]

    /** 按读取入口键取占位口径；未登记返 null。 */
    fun placeholderForEntry(entryKey: String): OfflinePlaceholder? = byEntryKey[entryKey]?.placeholder

    /**
     * 按资产路径反查：先精确命中入口键，再按目录前缀（`/` 结尾）匹配瓦片族路径。
     * 匹配不到返 null，调用方走自己既有的旧兜底，不抛。
     */
    fun findByAssetPath(path: String): OnDemandResource? {
        byEntryKey[path]?.let { return it }
        return catalog.firstOrNull { it.entryKey.endsWith("/") && path.startsWith(it.entryKey) }
    }

    /**
     * 首启必需集：按需大资源一律不参与首启必需判定，恒返回空不可变集。
     * 首启只依赖内置 P0 精选小样与核心阅读链路，未下载的大资源不在此集内。
     */
    fun firstStartRequiredIds(): Set<String> = emptySet()

    /** 该 id 是否参与首启必需集；清单内条目恒 false，未登记也返 false。 */
    fun requiredForFirstStart(id: String): Boolean = false
}
