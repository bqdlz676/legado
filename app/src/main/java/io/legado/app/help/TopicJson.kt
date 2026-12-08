package io.legado.app.help

import com.google.gson.JsonObject

/**
 * W911 · 主题 JSON 字段抽取共享扩展：cpc / marx 两份 TopicData 此前逐字重复同一套取值口径，
 * 抽到此处复用；行为与原私有实现逐字等价，不改解析结果、不补写缺考字段。
 *
 * 纯度边界：只做 Gson 取值与归一，不碰 Context / 资产 / 时钟，纯 JVM 可单测。
 */

/** 取字符串原始字段；非 primitive / 空白 / 缺失回落 null。 */
internal fun JsonObject.strOrNull(key: String): String? {
    val el = get(key) ?: return null
    if (!el.isJsonPrimitive) return null
    return el.asString.takeIf { it.isNotBlank() }
}

/** 取整型字段；非数字 / 0 / 缺失回落 null。0 常是缺省占位，不当真实年份或计数取值。 */
internal fun JsonObject.intOrNull(key: String): Int? {
    val el = get(key) ?: return null
    if (!el.isJsonPrimitive) return null
    return el.asString.toIntOrNull()?.takeIf { it != 0 }
}

/** 数组字段 → 字符串清单；非数组 / 空白项剔除。对象与 null 属脏数据，只保留 primitive 文本项。 */
internal fun JsonObject.jsonStringList(key: String): List<String> {
    val arr = runCatching { getAsJsonArray(key) }.getOrNull() ?: return emptyList()
    val out = ArrayList<String>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i]
        if (el != null && el.isJsonPrimitive) {
            el.asString.takeIf { it.isNotBlank() }?.let(out::add)
        }
    }
    return out
}
