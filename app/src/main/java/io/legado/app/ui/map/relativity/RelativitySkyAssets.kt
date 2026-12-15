package io.legado.app.ui.map.relativity

import com.google.gson.JsonObject
import io.legado.app.core.relativity.sky.PassThresholds
import io.legado.app.core.relativity.sky.RelativitySkyConfig
import io.legado.app.core.relativity.sky.SkySatellite
import io.legado.app.core.relativity.sky.SkyStation
import io.legado.app.core.relativity.sky.StalenessPolicy
import io.legado.app.help.data.DataAssets

/**
 * 第一人称天球数据包装配适配器（app 层，唯一碰 gson / assets 的入口）。
 *
 * ## 数据同源红线
 *
 * 三处视角（3D 地球仪 / 2D 地图 / 第一人称天球）只读同一份 R1 冻结数据包，本件解析后把 DTO
 * 交给 core 内核；展示层不再另算一套星历。字段口径逐字对应：
 * - 投影 / 拖拽 / 初始姿态 / 默认观测点 / 地球半径 ← `topics/relativity/observer_runtime.json`
 * - 过境阈值 / 时效政策 / 自测站点 / 星下点轨迹 / 过境窗口 ← `topics/relativity/ground_track.json`
 * - 卫星名 / 根数纪元 / 轨道高度 / 倾角 / 周期 ← `topics/relativity/satellites.json`
 *
 * 失败口径：任一主件缺失或解析异常 → 返回空 [RelativitySkyBundle]，内核落 missing 兜底态，
 * 不空白、不崩；不联网补实时 TLE，离线根数时效由政策档位标注。
 */
object RelativitySkyAssets {

    private const val RUNTIME_PATH = "topics/relativity/observer_runtime.json"
    private const val GROUND_PATH = "topics/relativity/ground_track.json"
    private const val SATELLITE_PATH = "topics/relativity/satellites.json"

    /** 装配结果；[satellites] 为空即缺数据，展示层落兜底态。 */
    data class RelativitySkyBundle(
        val config: RelativitySkyConfig,
        val thresholds: PassThresholds,
        val staleness: StalenessPolicy,
        val stations: List<SkyStation>,
        val satellites: List<SkySatellite>,
    )

    /** 读取并装配三件数据包；任一件不可用返回 null（调用方落兜底态）。 */
    fun load(): RelativitySkyBundle? {
        val runtime = readJson(RUNTIME_PATH) ?: return null
        val ground = readJson(GROUND_PATH) ?: return null
        val satellites = readJson(SATELLITE_PATH) ?: return null

        val config = parseConfig(runtime)
        val thresholds = parseThresholds(ground)
        val policy = parsePolicy(ground, runtime)
        val stations = parseStations(ground)
        val sats = parseSatellites(ground, satellites)
        if (sats.isEmpty()) return null
        return RelativitySkyBundle(config, thresholds, policy, stations, sats)
    }

    /** 数据包缺失时的最小兜底配置（不代表真实观测者位置，仅保证页面不空白）。 */
    fun defaultConfig(): RelativitySkyConfig = RelativitySkyConfig(
        projection = "spherical_altaz",
        fovDeg = 60.0,
        upAxis = "phoneY",
        sensorRequired = listOf("compass", "gyro"),
        fallbackNote = "无罗盘/陀螺仪时触屏拖动天球",
        initialAzDeg = 0.0,
        initialElDeg = 0.0,
        azPerScreenWidthDeg = 60.0,
        elPerScreenHeightDeg = 60.0,
        azWrapDeg = 360.0,
        elClampMin = -90.0,
        elClampMax = 90.0,
        defaultLat = 0.0,
        defaultLng = 0.0,
        defaultAltM = 0.0,
        defaultLabel = "赤道原点（专题演示默认点）",
        earthRadiusKm = 6378.137,
    )

    /** 兜底过境阈值（口径同 ground_track.passThresholds）。 */
    fun defaultThresholds(): PassThresholds = PassThresholds(
        minElevationDeg = 10.0,
        sampleStepSec = 10,
        minDurationSec = 60,
    )

    /** 兜底时效政策（口径同 stalenessPolicy：7 天可用 / 30 天降 low）。 */
    fun defaultPolicy(): StalenessPolicy = StalenessPolicy(okDays = 7, warnDays = 30)

    // ── 解析分支（取值失败一律兜底默认，不抛） ──

    private fun parseConfig(runtime: JsonObject): RelativitySkyConfig {
        val proj = runtime.obj("skyProjection")
        val fov = proj?.obj("fovDeg")?.double("default") ?: 60.0
        val drag = runtime.obj("dragToAzEl")
        val init = runtime.obj("initialAttitude")
        val def = runtime.obj("defaultObserver")
        val fallbackLat = def?.obj("fallbackLatLng")?.double("latDeg") ?: 0.0
        val fallbackLng = def?.obj("fallbackLatLng")?.double("lngDeg") ?: 0.0
        val constants = runtime.obj("constants")
        return RelativitySkyConfig(
            projection = proj?.str("projection") ?: "spherical_altaz",
            fovDeg = fov,
            upAxis = proj?.str("upAxis") ?: "phoneY",
            sensorRequired = proj?.strList("sensorRequired").orEmpty(),
            fallbackNote = proj?.str("fallback") ?: "无罗盘/陀螺仪时触屏拖动天球",
            initialAzDeg = init?.double("azDeg") ?: 0.0,
            initialElDeg = init?.double("elDeg") ?: 0.0,
            azPerScreenWidthDeg = drag?.double("azPerScreenWidthDeg") ?: 60.0,
            elPerScreenHeightDeg = drag?.double("elPerScreenHeightDeg") ?: 60.0,
            azWrapDeg = drag?.double("azWrapDeg") ?: 360.0,
            elClampMin = -90.0,
            elClampMax = 90.0,
            defaultLat = fallbackLat,
            defaultLng = fallbackLng,
            defaultAltM = def?.double("fallbackAltM") ?: 0.0,
            defaultLabel = def?.str("fallbackLabel") ?: "赤道原点（专题演示默认点）",
            earthRadiusKm = constants?.double("R_EQUATOR_KM") ?: 6378.137,
        )
    }

    private fun parseThresholds(ground: JsonObject): PassThresholds {
        val t = ground.obj("passThresholds")
        return PassThresholds(
            minElevationDeg = t?.double("minElevationDeg") ?: 10.0,
            sampleStepSec = t?.int("sampleStepSec") ?: 10,
            minDurationSec = t?.int("minDurationSec") ?: 60,
        )
    }

    private fun parsePolicy(ground: JsonObject, runtime: JsonObject): StalenessPolicy {
        val g = ground.obj("stalenessPolicy")
        val r = runtime.obj("stalenessPolicy")
        val okDays = g?.int("okDays") ?: r?.int("okDays") ?: 7
        val warnDays = g?.int("warnDays") ?: r?.int("warnDays") ?: 30
        return StalenessPolicy(okDays = okDays, warnDays = warnDays)
    }

    private fun parseStations(ground: JsonObject): List<SkyStation> {
        val arr = ground.objList("selfTestStations")
        val out = ArrayList<SkyStation>(arr.size)
        for (o in arr) {
            out += SkyStation(
                id = o.str("id") ?: continue,
                label = o.str("name") ?: o.str("id").orEmpty(),
                latDeg = o.double("latDeg") ?: 0.0,
                lngDeg = o.double("lngDeg") ?: 0.0,
            )
        }
        return out
    }

    private fun parseSatellites(ground: JsonObject, satellites: JsonObject): List<SkySatellite> {
        // 根数侧按 id 建索引，补名 / 纪元 / 轨道参数。
        val ephemeris = HashMap<String, JsonObject>()
        for (o in satellites.objList("satellites")) {
            o.str("id")?.let { ephemeris[it] = o }
        }
        val out = ArrayList<SkySatellite>()
        for (g in ground.objList("satellites")) {
            val id = g.str("id") ?: continue
            val ep = ephemeris[id]
            val orbit = ep?.obj("orbit")
            out += SkySatellite(
                id = id,
                name = ep?.str("name") ?: id,
                nameEn = ep?.str("nameEn").orEmpty(),
                epochISO = orbit?.str("epochISO"),
                altitudeKm = orbit?.double("altitudeKm") ?: 0.0,
                inclinationDeg = orbit?.double("i_deg") ?: orbit?.double("i") ?: 0.0,
                periodMin = orbit?.double("periodMin") ?: ep?.double("period_min") ?: 95.0,
                footprintRadiusKm = g.double("footprintRadiusKm") ?: 0.0,
                subsats = parseSubsats(g),
                windows = parseWindows(g),
            )
        }
        return out
    }

    private fun parseSubsats(g: JsonObject): List<io.legado.app.core.relativity.sky.SubsatPoint> {
        val arr = g.objList("subsats")
        val out = ArrayList<io.legado.app.core.relativity.sky.SubsatPoint>(arr.size)
        for (o in arr) {
            out += io.legado.app.core.relativity.sky.SubsatPoint(
                tOffsetSec = o.double("tOffsetSec") ?: 0.0,
                lat = o.double("lat") ?: 0.0,
                lng = o.double("lng") ?: 0.0,
                unwrapLng = o.double("unwrapLng") ?: o.double("lng") ?: 0.0,
            )
        }
        return out
    }

    private fun parseWindows(g: JsonObject): Map<String, List<io.legado.app.core.relativity.sky.PassWindow>> {
        val win = g.obj("windows") ?: return emptyMap()
        val out = HashMap<String, List<io.legado.app.core.relativity.sky.PassWindow>>()
        for (entry in win.entrySet()) {
            val arr = entry.value.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            val list = ArrayList<io.legado.app.core.relativity.sky.PassWindow>(arr.size())
            for (el in arr) {
                val o = runCatching { el.asJsonObject }.getOrNull() ?: continue
                list += io.legado.app.core.relativity.sky.PassWindow(
                    startSec = o.double("startSec") ?: continue,
                    endSec = o.double("endSec") ?: continue,
                    maxElDeg = o.double("maxElDeg") ?: 0.0,
                )
            }
            out[entry.key] = list
        }
        return out
    }

    // ── gson 取值小工具（内部，不抛异常） ──

    private fun readJson(path: String): JsonObject? =
        runCatching { DataAssets.readText(path)?.let { com.google.gson.JsonParser.parseString(it).asJsonObject } }
            .getOrNull()

    private fun JsonObject.obj(key: String): JsonObject? =
        runCatching { getAsJsonObject(key) }.getOrNull()

    private fun JsonObject.array(key: String): com.google.gson.JsonArray? =
        runCatching { getAsJsonArray(key) }.getOrNull()

    /** 数组字段 → 对象清单；非对象元素 / 缺失一律剔除，迭代侧不再判空。 */
    private fun JsonObject.objList(key: String): List<JsonObject> =
        array(key)?.mapNotNull { runCatching { it.asJsonObject }.getOrNull() } ?: emptyList()

    private fun JsonObject.str(key: String): String? {
        val el = get(key) ?: return null
        return runCatching { el.asString.takeIf { it.isNotBlank() } }.getOrNull()
    }

    private fun JsonObject.double(key: String): Double? {
        val el = get(key) ?: return null
        return runCatching { el.asString.toDoubleOrNull() }.getOrNull()
    }

    private fun JsonObject.int(key: String): Int? {
        val el = get(key) ?: return null
        return runCatching { el.asString.toIntOrNull() }.getOrNull()
    }

    private fun JsonObject.strList(key: String): List<String> {
        val arr = array(key) ?: return emptyList()
        val out = ArrayList<String>(arr.size())
        for (el in arr) {
            val s = runCatching { el.asString }.getOrNull() ?: continue
            if (s.isNotBlank()) out += s
        }
        return out
    }
}
