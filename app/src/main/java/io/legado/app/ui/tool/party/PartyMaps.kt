package io.legado.app.ui.tool.party

/**
 * D19 党史研究工具 · 原始条目 Map → 标量字段的纯 JVM 取值辅助。
 *
 * 模型层只消费已解析好的 [Map]，不直接持有 JSON / Context；assets JSON → Map 的读取
 * 归后续视图接线单（依赖 D14/D17 待接）。缺失 / 类型不符 / 空白回落 null，不抛缺字段异常。
 */
internal object PartyMaps {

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
