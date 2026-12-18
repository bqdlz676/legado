package io.legado.app.core.climate

/**
 * 大观园季节气候预设数据模型与内置默认值（纯 JVM 内核，零平台依赖）。
 *
 * 为什么归 core：绘制之前把场景气候预设（物象、温度、降水、积雪、地表材质、雾曲线、天空盒、
 * 太阳角度、IBL、水面材质、平台渲染档）解析成一棵不可变参数树；本件只做建模与兜底，
 * 不测量屏幕、不绘制、不读写 assets、不取网。不 import `android.*` / `androidx.*`
 * （纯度闸由 core 模块机械判红）。
 *
 * 口径冻结：四季必有春桃 / 夏荷 / 秋菊 / 冬雪；配置缺失、坏 JSON、未知枚举、越界数值
 * 一律回落内置默认值并在 [GardenClimatePreset.fallbackFields] 留痕；无可用季节时整体
 * 回落内置默认四季。默认值全部为代码常量，保证纯 JVM 单测可直接跑。
 */

/** 大观园气候预设根节点：解析结果不可变，[fellBack] 为真表示至少一个字段回落过。 */
data class GardenClimatePreset(
    val sceneId: String,
    val sceneName: String,
    val seasons: List<SeasonPreset>,
    val platformRender: Map<String, PlatformRenderConfig>,
    val fellBack: Boolean,
    val fallbackFields: Set<String>,
)

/** 单季气候预设；季节键取值限定 [GardenClimateDefaults.SEASONS]。 */
data class SeasonPreset(
    val season: String,
    val seasonName: String,
    val symbolId: String,
    val symbolName: String,
    val symbolDescription: String,
    val tempMinC: Double,
    val tempMaxC: Double,
    val precipitationLevel: String,
    val precipitationMm: Double,
    val snowEnabled: Boolean,
    val snowDepthCm: Double,
    val surfaceMaterialId: String,
    val generationRule: String,
    val fog: FogPreset,
    val skybox: SkyboxPreset,
    val ibl: IblPreset,
    val water: WaterPreset,
)

/** 雾过渡曲线：起雾距离 [fogStart]、浓雾距离 [fogEnd]、雾色 [fogColor]、初始浓度 [initialFog]、
 *  中段持续时长 [midDuration]、最大持续时长 [maxDuration]。 */
data class FogPreset(
    val fogStart: Double,
    val fogEnd: Double,
    val fogColor: String,
    val initialFog: Double,
    val midDuration: Double,
    val maxDuration: Double,
)

/** 天空盒与太阳角度：太阳高度角 [sunElevationDeg]、方位角 [sunAzimuthDeg]。 */
data class SkyboxPreset(
    val skyboxId: String,
    val sunElevationDeg: Double,
    val sunAzimuthDeg: Double,
)

/** 图像基于光照（IBL）预设：贴图 id 与强度 [intensity]。 */
data class IblPreset(
    val iblId: String,
    val intensity: Double,
)

/** 水面材质预设：材质 id、粗糙度 [roughness]、反射率 [reflectance]。 */
data class WaterPreset(
    val waterMaterialId: String,
    val roughness: Double,
    val reflectance: Double,
)

/** 平台渲染配置映射项：阴影 [shadows]、体积雾 [volumetricFog]、Bloom 档 [bloom]、
 *  点光源 [pointLights]、反射 [reflection]。 */
data class PlatformRenderConfig(
    val shadows: Boolean,
    val volumetricFog: Boolean,
    val bloom: String,
    val pointLights: Boolean,
    val reflection: Boolean,
)

/** 内置默认值与取值边界常量；默认四季与默认平台档均由代码构造，不读 assets。 */
object GardenClimateDefaults {

    /** 合法季节键全集：春 / 夏 / 秋 / 冬。未知季节键回落默认并留痕。 */
    val SEASONS: Set<String> = setOf("spring", "summer", "autumn", "winter")

    /** 合法降水档：无 / 小雨 / 中雨 / 大雨 / 雪。未知档回落 `none` 并留痕。 */
    val PRECIPITATION_LEVELS: Set<String> = setOf("none", "light_rain", "moderate_rain", "heavy_rain", "snow")

    /** 合法 Bloom 档：低 / 中 / 高。未知档回落该平台默认档（GL3 为 high，GL2 为 medium）并留痕。 */
    val BLOOM_TIERS: Set<String> = setOf("low", "medium", "high")

    /** 温度合法区间（摄氏度）：越界按最近端点收束并留痕。 */
    const val TEMP_MIN = -40.0
    const val TEMP_MAX = 60.0

    /** 降水量合法区间（mm）：负值收 0。 */
    const val PRECIP_MM_MIN = 0.0
    const val PRECIP_MM_MAX = 300.0

    /** 积雪深度合法区间（cm）：负值收 0。 */
    const val SNOW_DEPTH_MIN = 0.0
    const val SNOW_DEPTH_MAX = 200.0

    /** 雾距离合法区间（米）。 */
    const val FOG_START_MIN = 0.0
    const val FOG_START_MAX = 200.0
    const val FOG_END_MIN = 1.0
    const val FOG_END_MAX = 400.0

    /** 雾浓度 / IBL 强度 / 粗糙度 / 反射率合法区间（0..1 或 0..2）。 */
    const val RATIO_MIN = 0.0
    const val RATIO_MAX = 1.0
    const val IBL_INTENSITY_MIN = 0.0
    const val IBL_INTENSITY_MAX = 2.0

    /** 时长合法区间（秒）。 */
    const val DURATION_MIN = 0.0
    const val DURATION_MAX = 120.0

    /** 太阳高度角 / 方位角合法区间。 */
    const val SUN_ELEV_MIN = -90.0
    const val SUN_ELEV_MAX = 90.0
    const val SUN_AZIM_MIN = 0.0
    const val SUN_AZIM_MAX = 360.0

    /** 兜底场景 id / 名称。 */
    const val FALLBACK_SCENE_ID = "daguanyuan"
    const val FALLBACK_SCENE_NAME = "大观园"

    /** 兜底雾曲线：字段名对齐规格 fog_start / fog_end / fog_color / 初始雾 / 中间时长 / 最大时长。 */
    val FALLBACK_FOG: FogPreset = FogPreset(
        fogStart = 12.0,
        fogEnd = 60.0,
        fogColor = "#C9D8E6",
        initialFog = 0.35,
        midDuration = 4.0,
        maxDuration = 12.0,
    )

    /** 兜底天空盒 / IBL / 水面材质。 */
    val FALLBACK_SKYBOX: SkyboxPreset = SkyboxPreset("skybox_default", 45.0, 150.0)
    val FALLBACK_IBL: IblPreset = IblPreset("ibl_default", 0.85)
    val FALLBACK_WATER: WaterPreset = WaterPreset("water_default", 0.15, 0.60)

    /** 兜底平台档：GL3 全开、GL2 降档；键名对齐平台绑定口径。 */
    fun platformMap(): Map<String, PlatformRenderConfig> = mapOf(
        "android_gl3" to PlatformRenderConfig(
            shadows = true, volumetricFog = true, bloom = "high", pointLights = true, reflection = true,
        ),
        "android_gl2" to PlatformRenderConfig(
            shadows = false, volumetricFog = false, bloom = "medium", pointLights = false, reflection = false,
        ),
    )

    /** 按季节键构造内置默认季；未知键按春兜底。 */
    fun defaultSeason(season: String): SeasonPreset = when (season) {
        "summer" -> SeasonPreset(
            season = "summer", seasonName = "夏", symbolId = "lotus", symbolName = "夏荷",
            symbolDescription = "荷塘接天，荷叶田田，菡萏映水而立。",
            tempMinC = 22.0, tempMaxC = 34.0, precipitationLevel = "moderate_rain",
            precipitationMm = 32.0, snowEnabled = false, snowDepthCm = 0.0,
            surfaceMaterialId = "summer_pond", generationRule = "荷叶荷花按水面分区生成，盛夏最盛。",
            fog = FALLBACK_FOG, skybox = FALLBACK_SKYBOX, ibl = FALLBACK_IBL, water = FALLBACK_WATER,
        )
        "autumn" -> SeasonPreset(
            season = "autumn", seasonName = "秋", symbolId = "chrysanthemum", symbolName = "秋菊",
            symbolDescription = "篱边菊黄，随秋风沿山石小径次第开放。",
            tempMinC = 8.0, tempMaxC = 20.0, precipitationLevel = "light_rain",
            precipitationMm = 4.0, snowEnabled = false, snowDepthCm = 0.0,
            surfaceMaterialId = "autumn_gravel", generationRule = "菊花按篱落与山石根脚布点，配落叶碎石。",
            fog = FALLBACK_FOG, skybox = FALLBACK_SKYBOX, ibl = FALLBACK_IBL, water = FALLBACK_WATER,
        )
        "winter" -> SeasonPreset(
            season = "winter", seasonName = "冬", symbolId = "snow", symbolName = "冬雪",
            symbolDescription = "大雪压檐，琉璃世界一片素白。",
            tempMinC = -6.0, tempMaxC = 5.0, precipitationLevel = "snow",
            precipitationMm = 26.0, snowEnabled = true, snowDepthCm = 12.0,
            surfaceMaterialId = "winter_snow", generationRule = "积雪分层堆积，水面结薄冰，不生成阔叶花株。",
            fog = FALLBACK_FOG, skybox = FALLBACK_SKYBOX, ibl = FALLBACK_IBL, water = FALLBACK_WATER,
        )
        else -> SeasonPreset(
            season = "spring", seasonName = "春", symbolId = "peach_blossom", symbolName = "春桃",
            symbolDescription = "桃枝灼灼，沿沁芳溪两岸盛放，落英随水漂入池中。",
            tempMinC = 6.0, tempMaxC = 22.0, precipitationLevel = "light_rain",
            precipitationMm = 18.0, snowEnabled = false, snowDepthCm = 0.0,
            surfaceMaterialId = "spring_lawn", generationRule = "桃株按溪岸与院落布点，花期全春。",
            fog = FALLBACK_FOG, skybox = FALLBACK_SKYBOX, ibl = FALLBACK_IBL, water = FALLBACK_WATER,
        )
    }

    /** 整体内置默认预设：四季齐全、两平台档齐全、无回落痕迹。 */
    fun preset(fellBack: Boolean = false, fallbackFields: Set<String> = emptySet()): GardenClimatePreset =
        GardenClimatePreset(
            sceneId = FALLBACK_SCENE_ID,
            sceneName = FALLBACK_SCENE_NAME,
            seasons = SEASONS.map { defaultSeason(it) },
            platformRender = platformMap(),
            fellBack = fellBack,
            fallbackFields = fallbackFields,
        )
}
