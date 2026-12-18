package io.legado.app.ui.map.replay.timeline

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 回放时间轴 JSON 解析器（纯 JVM，Gson；不引 Android 资源）。
 *
 * 铁律：坏 JSON / 缺字段不死——解析异常、根节点类型错位、events 缺失或空、条目字段不全，
 * 全部收口为 [ReplayResult.Unavailable] 并带可读原因，绝不把异常抛到宿主 UI。
 * 单条事件无法解析时跳过并累计原因；全部跳过后时间轴判不可用。
 */
object ReplayTimelineParser {

    /** 解析入口：永不抛异常。 */
    fun parse(json: String?): ReplayResult<ReplayTimeline> {
        if (json.isNullOrBlank()) {
            return ReplayResult.Unavailable("回放数据为空或断网未读到")
        }
        val root = try {
            JsonParser.parseString(json)
        } catch (t: Throwable) {
            return ReplayResult.Unavailable("JSON 解析失败：${t.javaClass.simpleName}")
        }
        if (root == null || !root.isJsonObject) {
            return ReplayResult.Unavailable("JSON 根节点不是对象")
        }
        val obj = root.asJsonObject
        val eventsElement = if (obj.has("events") && obj.get("events").isJsonArray) {
            obj.getAsJsonArray("events")
        } else {
            return ReplayResult.Unavailable("缺少 events 事件数组")
        }

        val events = mutableListOf<ReplayEvent>()
        val warnings = mutableListOf<String>()
        eventsElement.forEach { element ->
            if (element == null || !element.isJsonObject) {
                warnings += "事件条目非对象，已跳过"
                return@forEach
            }
            val eventObj = element.asJsonObject
            val timeMs = readTimeMs(eventObj)
            if (timeMs == null) {
                warnings += "事件缺 timeMs 数值，已跳过"
                return@forEach
            }
            val cue = readCue(eventObj, warnings)
            if (cue == null) {
                warnings += "事件 cue 缺失或类型不明，已跳过"
                return@forEach
            }
            events += ReplayEvent(timeMs, cue)
        }

        if (events.isEmpty()) {
            val reason = if (warnings.isEmpty()) "events 内无有效事件" else warnings.joinToString("；")
            return ReplayResult.Unavailable(reason)
        }
        return ReplayTimeline.from(events)
    }

    private fun readTimeMs(eventObj: JsonObject): Long? {
        if (!eventObj.has("timeMs") || eventObj.get("timeMs").isJsonNull) return null
        return try {
            eventObj.getAsJsonPrimitive("timeMs").asLong
        } catch (_: Throwable) {
            null
        }
    }

    private fun readCue(
        eventObj: JsonObject,
        warnings: MutableList<String>,
    ): ReplayCue? {
        // cue 优先取独立 cue 对象；缺省再在事件对象内联读取，兼容两种打包形态。
        val cueObj = when {
            eventObj.has("cue") && eventObj.get("cue").isJsonObject -> eventObj.getAsJsonObject("cue")
            else -> eventObj
        }
        if (!cueObj.has("type") || cueObj.get("type").isJsonNull) return null
        val type = try {
            cueObj.getAsJsonPrimitive("type").asString
        } catch (_: Throwable) {
            return null
        }
        return when (type) {
            "camera" -> CameraCue(
                target = readStringOrNull(cueObj, "target"),
                zoom = readDoubleOrNull(cueObj, "zoom"),
                durationMs = readLong(cueObj, "durationMs", 0L),
            )
            "weather" -> {
                val kind = readWeatherKind(readStringOrNull(cueObj, "kind"), warnings)
                WeatherCue(kind, readDouble(cueObj, "intensity", 0.0))
            }
            "light" -> LightCue(
                preset = readLightPreset(readStringOrNull(cueObj, "preset"), warnings),
                light = readDoubleOrNull(cueObj, "light"),
            )
            "marker" -> {
                val markerId = readStringOrNull(cueObj, "markerId") ?: return null
                MarkerCue(markerId, readBool(cueObj, "highlighted", true))
            }
            "text" -> {
                val title = readStringOrNull(cueObj, "title") ?: return null
                TextCardCue(title, readString(cueObj, "body", ""))
            }
            else -> {
                warnings += "未知 cue 类型：$type"
                null
            }
        }
    }

    private fun readWeatherKind(raw: String?, warnings: MutableList<String>): ReplayWeatherKind {
        val match = ReplayWeatherKind.entries.firstOrNull { it.name == raw }
        if (match == null && raw != null) warnings += "天气种类未知：$raw"
        return match ?: ReplayWeatherKind.CLEAR
    }

    private fun readLightPreset(raw: String?, warnings: MutableList<String>): ReplayLightPreset? {
        if (raw == null) return null
        val match = ReplayLightPreset.entries.firstOrNull { it.name == raw }
        if (match == null) warnings += "光照预设未知：$raw"
        return match
    }

    private fun readStringOrNull(obj: JsonObject, key: String): String? {
        if (!obj.has(key) || obj.get(key).isJsonNull) return null
        return try {
            obj.getAsJsonPrimitive(key).asString.ifBlank { null }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readString(obj: JsonObject, key: String, fallback: String): String =
        readStringOrNull(obj, key) ?: fallback

    private fun readDoubleOrNull(obj: JsonObject, key: String): Double? {
        if (!obj.has(key) || obj.get(key).isJsonNull) return null
        return try {
            obj.getAsJsonPrimitive(key).asDouble
        } catch (_: Throwable) {
            null
        }
    }

    private fun readDouble(obj: JsonObject, key: String, fallback: Double): Double =
        readDoubleOrNull(obj, key) ?: fallback

    private fun readLong(obj: JsonObject, key: String, fallback: Long): Long {
        if (!obj.has(key) || obj.get(key).isJsonNull) return fallback
        return try {
            obj.getAsJsonPrimitive(key).asLong
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun readBool(obj: JsonObject, key: String, fallback: Boolean): Boolean {
        if (!obj.has(key) || obj.get(key).isJsonNull) return fallback
        return try {
            obj.getAsJsonPrimitive(key).asBoolean
        } catch (_: Throwable) {
            fallback
        }
    }
}
