package io.legado.app.core.bookendsheet.colophon

object ColophonFallback {

    /**
     * 仅补缺失字段：空串/纯空白视同缺失，已有值绝不被 defaults 覆盖。
     * defaults 的键约定为 title/author/sourceName/versionLabel，未命中键忽略。
     */
    fun fillMissing(c: Colophon, defaults: Map<String, String>): Colophon {
        fun pick(current: String, key: String): String =
            if (current.isBlank()) defaults[key]?.takeIf { it.isNotBlank() } ?: current else current
        val mergedFields = LinkedHashMap(c.fields)
        for ((k, v) in defaults) {
            // 扩展字段同样只补不覆盖：原 map 缺该键或原值为空才写入。
            val old = mergedFields[k]
            if (old == null || old.isBlank()) mergedFields[k] = v
        }
        return c.copy(
            title = pick(c.title, "title"),
            author = pick(c.author, "author"),
            sourceName = pick(c.sourceName, "sourceName"),
            versionLabel = pick(c.versionLabel, "versionLabel"),
            fields = mergedFields
        )
    }
}
