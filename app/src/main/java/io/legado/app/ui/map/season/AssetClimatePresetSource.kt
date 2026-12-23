package io.legado.app.ui.map.season

import com.google.gson.JsonParser
import io.legado.app.help.data.DataAssets

/**
 * MAP-SEASON-01 · climate.json 生产加载器（接主路径）。
 *
 * 〔口径〕`assets/map/climate.json` 的 `seasons[]` 是四季成员数组；按当前季节键挑成员，
 * 解析成 [ClimatePreset]。读不到 / 字段缺件 / 雾段非法一律返 null，由 [WorldSeasonService]
 * 回落内置四季，不空白、不崩、不新造要素。
 *
 * 〔可测〕文本读取由构造口注入 lambda，纯 JVM 单测可挂字符串桩；生产侧由 [MapSeasonServiceFactory]
 * 经 [DataAssets] 包优先 / 内置回落读取，目录被排除时返 null 走兜底。
 */
class AssetClimatePresetSource(
    private val reader: () -> String?,
) : ClimatePresetSource {

    /** 旧口面：无季节键时不挑成员，返 null 回落内置默认。 */
    override fun load(): ClimatePreset? = null

    override fun load(season: String): ClimatePreset? = parse(reader(), season)

    private fun parse(text: String?, season: String): ClimatePreset? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val root = JsonParser.parseString(text).asJsonObject
            val seasons = root.getAsJsonArray("seasons") ?: return@runCatching null
            val obj = seasons
                .firstOrNull { it.isJsonObject && it.asJsonObject.get("season")?.asString == season }
                ?.asJsonObject ?: return@runCatching null

            val fogObj = obj.getAsJsonObject("fog") ?: return@runCatching null
            val platformObj = obj.getAsJsonObject("platform") ?: return@runCatching null

            val fogStart = fogObj.get("start")?.asFloat ?: return@runCatching null
            val fogEnd = fogObj.get("end")?.asFloat ?: return@runCatching null
            val fogColor = fogObj.get("color")?.asString ?: return@runCatching null
            // FogParams 收口 0..1 与 end>=start 校验；非法配置不挂半套预设，整体回落内置默认。
            val fog = runCatching { FogParams(fogStart, fogEnd, fogColor) }.getOrNull()
                ?: return@runCatching null

            val platform = PlatformRenderConfig(
                shadow = platformObj.get("shadow")?.asBoolean ?: return@runCatching null,
                volumetricFog = platformObj.get("volumetricFog")?.asBoolean ?: return@runCatching null,
                bloom = platformObj.get("bloom")?.asBoolean ?: return@runCatching null,
                pointLights = platformObj.get("pointLights")?.asBoolean ?: return@runCatching null,
                reflections = platformObj.get("reflections")?.asBoolean ?: return@runCatching null,
            )

            ClimatePreset(
                season = season,
                temperatureC = obj.get("temperatureC")?.asDouble ?: return@runCatching null,
                precipitationMm = obj.get("precipitationMm")?.asDouble ?: return@runCatching null,
                snow = obj.get("snow")?.asBoolean ?: return@runCatching null,
                surfaceMaterial = obj.get("surfaceMaterial")?.asString ?: return@runCatching null,
                fog = fog,
                platform = platform,
                // 物候标签缺件留空串；服务默认物候只在内置预设上挂，来源预设不补写假物候。
                hou = obj.get("hou")?.asString ?: "",
            )
        }.getOrNull()
    }
}

/**
 * 世界季节服务生产装配口：经 [DataAssets] 读 `map/climate.json` 注入 [WorldSeasonService]。
 *
 * 〔边界〕数据包未装 / 资产被排除时 [DataAssets.readText] 返 null，来源返 null，
 * 服务全程用内置四季兜底；装配不抛、不阻塞地图页打开。
 */
object MapSeasonServiceFactory {

    /** 气候预设内置资产路径（包优先、内置回落，见 DataAssets 读取口径）。 */
    const val CLIMATE_ASSET: String = "map/climate.json"

    /** 按初始公历月份建服务；季节切换走服务自身 selectMonth / selectSeason。 */
    fun fromAssets(initialMonth: Int): WorldSeasonService =
        WorldSeasonService(
            source = AssetClimatePresetSource { DataAssets.readText(CLIMATE_ASSET) },
            initialMonth = initialMonth,
        )
}
