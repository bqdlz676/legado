package io.legado.app.core.climate

/**
 * 大观园气候预设解析器（纯 Kotlin，零 Android / 零三方 JSON 库）。
 *
 * 为什么自带最小 JSON：core 模块 main 侧不引入任何平台/三方库，test 侧只有 JUnit4，
 * 既有单测无 gson / kotlinx-serialization / org.json 先例；本件内联 [JsonLite]
 * 只覆盖对象 / 数组 / 字符串 / 数字 / 布尔 / null，满足预设文件需要。
 *
 * 契约：[parse] 永不抛异常——坏 JSON、缺字段、未知枚举、越界数值、空季节列表、非对象根
 * 全部回落内置默认值，回落点以点号路径记入 [GardenClimatePreset.fallbackFields]；
 * 无可用季节时整体回落内置默认四季。解析过程不读 assets、不取网、不改入参。
 */
object GardenClimateParser {

    /** 解析入口：入参为空串 / 坏 JSON / 任意异常都返回合法默认预设，不向外抛。 */
    fun parse(raw: String?): GardenClimatePreset = try {
        Ctx().build(raw)
    } catch (t: Throwable) {
        GardenClimateDefaults.preset(fellBack = true, fallbackFields = setOf("root"))
    }

    /** 单次解析的回落记录上下文；每次 [parse] 新建一份，互不串状态。 */
    private class Ctx {

        val fallback: MutableSet<String> = mutableSetOf()

        fun build(raw: String?): GardenClimatePreset {
            val root = if (raw.isNullOrBlank()) {
                fallback.add("root")
                null
            } else {
                JsonLite.parse(raw)
            }
            if (root !is Map<*, *>) {
                if (fallback.isEmpty()) fallback.add("root")
                return GardenClimateDefaults.preset(fellBack = true, fallbackFields = fallback)
            }

            val sceneId = str(root, "scene_id", "scene_id", GardenClimateDefaults.FALLBACK_SCENE_ID)
            val sceneName = str(root, "scene_name", "scene_name", GardenClimateDefaults.FALLBACK_SCENE_NAME)
            val seasons = parseSeasons(root)
            val platform = parsePlatform(root)

            return GardenClimatePreset(
                sceneId = sceneId,
                sceneName = sceneName,
                seasons = seasons,
                platformRender = platform,
                fellBack = fallback.isNotEmpty(),
                fallbackFields = fallback,
            )
        }

        private fun parseSeasons(root: Map<*, *>): List<SeasonPreset> {
            val raw = root["seasons"]
            if (raw !is List<*>) {
                fallback.add("seasons")
                return GardenClimateDefaults.SEASONS.map { GardenClimateDefaults.defaultSeason(it) }
            }
            val parsed = raw.mapIndexed { i, entry ->
                if (entry is Map<*, *>) parseSeason(entry, i) else {
                    fallback.add("seasons[$i]")
                    GardenClimateDefaults.defaultSeason("spring")
                }
            }
            if (parsed.isEmpty()) {
                fallback.add("seasons")
                return GardenClimateDefaults.SEASONS.map { GardenClimateDefaults.defaultSeason(it) }
            }
            return parsed
        }

        private fun parseSeason(m: Map<*, *>, index: Int): SeasonPreset {
            val p = "seasons[$index]"
            val seasonKey = str(m, "season", "$p.season", "spring", GardenClimateDefaults.SEASONS)
            val def = GardenClimateDefaults.defaultSeason(seasonKey)

            val temp = obj(m, "temperature", "$p.temperature")
            val precip = obj(m, "precipitation", "$p.precipitation")
            val snow = obj(m, "snow_cover", "$p.snow_cover")
            val fogMap = obj(m, "fog", "$p.fog")
            val skyMap = obj(m, "skybox", "$p.skybox")
            val iblMap = obj(m, "ibl", "$p.ibl")
            val waterMap = obj(m, "water_material", "$p.water_material")

            val fog = FogPreset(
                fogStart = dbl(fogMap, "fog_start", "$p.fog.fog_start", def.fog.fogStart,
                    GardenClimateDefaults.FOG_START_MIN, GardenClimateDefaults.FOG_START_MAX),
                fogEnd = dbl(fogMap, "fog_end", "$p.fog.fog_end", def.fog.fogEnd,
                    GardenClimateDefaults.FOG_END_MIN, GardenClimateDefaults.FOG_END_MAX),
                fogColor = str(fogMap, "fog_color", "$p.fog.fog_color", def.fog.fogColor),
                initialFog = dbl(fogMap, "initial_fog", "$p.fog.initial_fog", def.fog.initialFog,
                    GardenClimateDefaults.RATIO_MIN, GardenClimateDefaults.RATIO_MAX),
                midDuration = dbl(fogMap, "mid_duration", "$p.fog.mid_duration", def.fog.midDuration,
                    GardenClimateDefaults.DURATION_MIN, GardenClimateDefaults.DURATION_MAX),
                maxDuration = dbl(fogMap, "max_duration", "$p.fog.max_duration", def.fog.maxDuration,
                    GardenClimateDefaults.DURATION_MIN, GardenClimateDefaults.DURATION_MAX),
            )
            val skybox = SkyboxPreset(
                skyboxId = str(skyMap, "skybox_id", "$p.skybox.skybox_id", def.skybox.skyboxId),
                sunElevationDeg = dbl(skyMap, "sun_elevation_deg", "$p.skybox.sun_elevation_deg",
                    def.skybox.sunElevationDeg, GardenClimateDefaults.SUN_ELEV_MIN, GardenClimateDefaults.SUN_ELEV_MAX),
                sunAzimuthDeg = dbl(skyMap, "sun_azimuth_deg", "$p.skybox.sun_azimuth_deg",
                    def.skybox.sunAzimuthDeg, GardenClimateDefaults.SUN_AZIM_MIN, GardenClimateDefaults.SUN_AZIM_MAX),
            )
            val ibl = IblPreset(
                iblId = str(iblMap, "ibl_id", "$p.ibl.ibl_id", def.ibl.iblId),
                intensity = dbl(iblMap, "intensity", "$p.ibl.intensity", def.ibl.intensity,
                    GardenClimateDefaults.IBL_INTENSITY_MIN, GardenClimateDefaults.IBL_INTENSITY_MAX),
            )
            val water = WaterPreset(
                waterMaterialId = str(waterMap, "water_material_id", "$p.water_material.water_material_id",
                    def.water.waterMaterialId),
                roughness = dbl(waterMap, "roughness", "$p.water_material.roughness", def.water.roughness,
                    GardenClimateDefaults.RATIO_MIN, GardenClimateDefaults.RATIO_MAX),
                reflectance = dbl(waterMap, "reflectance", "$p.water_material.reflectance", def.water.reflectance,
                    GardenClimateDefaults.RATIO_MIN, GardenClimateDefaults.RATIO_MAX),
            )

            return def.copy(
                symbolId = str(m, "symbol_id", "$p.symbol_id", def.symbolId),
                symbolName = str(m, "symbol_name", "$p.symbol_name", def.symbolName),
                symbolDescription = str(m, "symbol_description", "$p.symbol_description", def.symbolDescription),
                tempMinC = dbl(temp, "min_c", "$p.temperature.min_c", def.tempMinC,
                    GardenClimateDefaults.TEMP_MIN, GardenClimateDefaults.TEMP_MAX),
                tempMaxC = dbl(temp, "max_c", "$p.temperature.max_c", def.tempMaxC,
                    GardenClimateDefaults.TEMP_MIN, GardenClimateDefaults.TEMP_MAX),
                precipitationLevel = str(precip, "level", "$p.precipitation.level", def.precipitationLevel,
                    GardenClimateDefaults.PRECIPITATION_LEVELS),
                precipitationMm = dbl(precip, "mm", "$p.precipitation.mm", def.precipitationMm,
                    GardenClimateDefaults.PRECIP_MM_MIN, GardenClimateDefaults.PRECIP_MM_MAX),
                snowEnabled = bool(snow, "enabled", "$p.snow_cover.enabled", def.snowEnabled),
                snowDepthCm = dbl(snow, "depth_cm", "$p.snow_cover.depth_cm", def.snowDepthCm,
                    GardenClimateDefaults.SNOW_DEPTH_MIN, GardenClimateDefaults.SNOW_DEPTH_MAX),
                surfaceMaterialId = str(m, "surface_material_id", "$p.surface_material_id", def.surfaceMaterialId),
                generationRule = str(m, "generation_rule", "$p.generation_rule", def.generationRule),
                fog = fog,
                skybox = skybox,
                ibl = ibl,
                water = water,
            )
        }

        private fun parsePlatform(root: Map<*, *>): Map<String, PlatformRenderConfig> {
            val raw = obj(root, "platform_render", "platform_render")
            val defaults = GardenClimateDefaults.platformMap()
            if (raw == null) return defaults
            val out = mutableMapOf<String, PlatformRenderConfig>()
            for ((key, def) in defaults) {
                val entry = raw[key]
                if (entry !is Map<*, *>) {
                    fallback.add("platform_render.$key")
                    out[key] = def
                    continue
                }
                val p = "platform_render.$key"
                out[key] = PlatformRenderConfig(
                    shadows = bool(entry, "shadows", "$p.shadows", def.shadows),
                    volumetricFog = bool(entry, "volumetric_fog", "$p.volumetric_fog", def.volumetricFog),
                    bloom = str(entry, "bloom", "$p.bloom", def.bloom, GardenClimateDefaults.BLOOM_TIERS),
                    pointLights = bool(entry, "point_lights", "$p.point_lights", def.pointLights),
                    reflection = bool(entry, "reflection", "$p.reflection", def.reflection),
                )
            }
            return out
        }

        // ---- 取值小工具：缺类型 / 越界 / 未知枚举一律记录回落路径 ----

        private fun str(m: Map<*, *>?, key: String, path: String, def: String,
                        allowed: Set<String>? = null): String {
            val v = m?.get(key)
            if (v !is String) { fallback.add(path); return def }
            if (allowed != null && v !in allowed) { fallback.add(path); return def }
            return v
        }

        private fun dbl(m: Map<*, *>?, key: String, path: String, def: Double,
                        min: Double, max: Double): Double {
            val v = m?.get(key)
            if (v !is Number) { fallback.add(path); return def }
            val d = v.toDouble()
            if (d.isNaN() || d < min || d > max) { fallback.add(path); return d.coerceIn(min, max) }
            return d
        }

        private fun bool(m: Map<*, *>?, key: String, path: String, def: Boolean): Boolean {
            val v = m?.get(key)
            if (v !is Boolean) { fallback.add(path); return def }
            return v
        }

        private fun obj(m: Map<*, *>?, key: String, path: String): Map<*, *>? {
            val v = m?.get(key)
            if (v is Map<*, *>) return v
            fallback.add(path)
            return null
        }
    }
}

/**
 * 最小 JSON 解析器：仅支持对象 / 数组 / 字符串 / 数字 / 布尔 / null；
 * 任何语法错位返回 `null`，由上层整体回落，不向外抛。
 */
private object JsonLite {

    fun parse(input: String): Any? {
        val t = Tokens(input)
        val v = t.value()
        t.skipWs()
        return if (t.atEnd()) v else null
    }

    private class Tokens(val s: String) {
        private var i = 0

        fun atEnd(): Boolean = i >= s.length

        fun skipWs() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun value(): Any? {
            skipWs()
            if (atEnd()) return null
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> num()
            }
        }

        private fun obj(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++; skipWs()
            if (peek('}')) {
                i++
                return out
            }
            while (true) {
                skipWs()
                val k = str()
                skipWs(); expect(':'); skipWs()
                out[k] = value()
                skipWs()
                when {
                    peek(',') -> { i++; continue }
                    peek('}') -> break
                    else -> return out
                }
            }
            i++
            return out
        }

        private fun arr(): List<Any?> {
            val out = mutableListOf<Any?>()
            i++; skipWs()
            if (peek(']')) {
                i++
                return out
            }
            while (true) {
                out += value()
                skipWs()
                when {
                    peek(',') -> { i++; continue }
                    peek(']') -> break
                    else -> return out
                }
            }
            i++
            return out
        }

        private fun str(): String {
            val sb = StringBuilder()
            i++
            while (!atEnd()) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s[i++]
                        when (e) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = s.substring(i, i + 4); i += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> return sb.toString()
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun literal(word: String, v: Any?): Any? {
            return if (s.startsWith(word, i)) { i += word.length; v } else null
        }

        private fun num(): Any? {
            val start = i
            while (!atEnd() && (s[i].isDigit() || s[i] in "-+.eE")) i++
            return s.substring(start, i).toDoubleOrNull()
        }

        private fun peek(c: Char): Boolean = !atEnd() && s[i] == c

        private fun expect(c: Char) {
            if (peek(c)) i++
        }
    }
}
