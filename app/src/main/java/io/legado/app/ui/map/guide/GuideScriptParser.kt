package io.legado.app.ui.map.guide

import com.google.gson.JsonParser

/**
 * 引导脚本 JSON 解析器（纯 JVM，Gson；不引 Android 资源）。
 *
 * 铁律：解析层对残缺 / 非法数据全部兜底——字段缺失给默认值，类型错位跳过该步，
 * 任何异常都不抛到壳层；失败按 [GuideResourceOutcome] 显式分类，供 kill switch 断言。
 */
object GuideScriptParser {

    /** 解析入口：永不抛异常。json 为 null / 空白按缺失处理。 */
    fun parse(json: String?): GuideResourceOutcome {
        if (json.isNullOrBlank()) return GuideResourceOutcome.Missing

        val root = try {
            JsonParser.parseString(json)
        } catch (t: Throwable) {
            return GuideResourceOutcome.Invalid
        }
        if (root == null || !root.isJsonObject) return GuideResourceOutcome.Invalid
        val obj = root.asJsonObject

        val id = primitiveString(obj, "id")
        val version = primitiveInt(obj, "version")
        val stepsElement = obj.get("steps")
        if (stepsElement == null || !stepsElement.isJsonArray) return GuideResourceOutcome.Invalid

        val steps = stepsElement.asJsonArray.mapNotNull { stepEl ->
            val stepObj = stepEl?.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val stepId = primitiveString(stepObj, "id")
            val title = primitiveString(stepObj, "title")
            val body = primitiveString(stepObj, "body")
            val anchor = primitiveString(stepObj, "anchor")
            // 四要素缺一即跳过该步；整步残缺不污染其余步骤。
            if (stepId.isEmpty() || title.isEmpty() || body.isEmpty() || anchor.isEmpty()) {
                return@mapNotNull null
            }
            GuideStep(stepId, title, body, anchor)
        }
        if (steps.isEmpty()) return GuideResourceOutcome.Empty
        return GuideResourceOutcome.Ready(GuideScript(id = id, version = version, steps = steps))
    }

    /** 取字符串原语；非原语 / 空串回落空串，不抛类型错位异常。 */
    private fun primitiveString(obj: com.google.gson.JsonObject, key: String): String =
        obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()

    /** 取整数原语；非原语回落 0，不抛类型错位异常。 */
    private fun primitiveInt(obj: com.google.gson.JsonObject, key: String): Int =
        obj.get(key)?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
}
