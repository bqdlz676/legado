package io.legado.app.ui.tool.marx

/**
 * D18 马克思研究工具 · 原始条目 Map → 标量字段的纯 JVM 取值辅助。
 *
 * 为什么独立成内部小工具：模型层只消费「已被外层解析好的 [Map]」，不直接持有 JSON /
 * Android Context；assets JSON → Map 的读取接线归后续视图层（依赖 D14/D17 待接）。
 * 所有取值容错：缺失 / 类型不符 / 空白一律回落 null，不抛缺字段异常（路线 D18 §4.5 缺字段口径）。
 */
internal object MarxMaps {

    fun str(map: Map<String, Any?>, key: String): String? =
        (map[key] as? String)?.trim().takeIf { !it.isNullOrEmpty() }

    fun int(map: Map<String, Any?>, key: String): Int? = when (val v = map[key]) {
        is Int -> v
        is Long -> v.toInt()
        is Double -> v.toInt()
        is String -> v.trim().toIntOrNull()
        else -> null
    }

    fun dbl(map: Map<String, Any?>, key: String): Double? = when (val v = map[key]) {
        is Double -> v
        is Int -> v.toDouble()
        is Long -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    fun list(map: Map<String, Any?>, key: String): List<Any?> =
        (map[key] as? List<Any?>) ?: emptyList()

    fun strList(map: Map<String, Any?>, key: String): List<String> =
        list(map, key).mapNotNull { (it as? String)?.trim().takeIf { s -> !s.isNullOrEmpty() } }
}
