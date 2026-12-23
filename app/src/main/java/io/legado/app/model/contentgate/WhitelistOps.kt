package io.legado.app.model.contentgate

/**
 * 白名单纯集合运算（R56）。
 *
 * 只做 `Map<Kind.name, List<key>>` 的不可变变换，不触碰 CacheManager / appDb /
 * Android 运行时，便于纯 JVM 单测；持久化读写由 [io.legado.app.model.ContentGate] 收口。
 * 存储形状不变：外层键为 [io.legado.app.model.ContentGate.Kind.name]，值为放行 key 列表。
 */
internal object WhitelistOps {

    /** 追加一条；同 key 已存在时原样返回（调用方据此跳过写库）。 */
    fun add(map: Map<String, List<String>>, kind: String, key: String): Map<String, List<String>> {
        val keys = map[kind].orEmpty()
        if (keys.any { it == key }) return map
        val out = LinkedHashMap(map)
        out[kind] = keys + key
        return out
    }

    /** 移除一条；对应类别清空后不留空数组；整表空时返回空 Map。 */
    fun remove(map: Map<String, List<String>>, kind: String, key: String): Map<String, List<String>> {
        val remaining = map[kind].orEmpty().filterNot { it == key }
        val out = LinkedHashMap<String, List<String>>()
        for ((k, v) in map) {
            when (k) {
                kind -> if (remaining.isNotEmpty()) out[k] = remaining
                else -> out[k] = v
            }
        }
        return out
    }

    /** 展开为 (kind, key) 序列；空 key 条目跳过，保持外层顺序。 */
    fun entries(map: Map<String, List<String>>): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        map.forEach { (kind, keys) ->
            keys.forEach { key -> if (key.isNotBlank()) out += kind to key }
        }
        return out
    }
}
