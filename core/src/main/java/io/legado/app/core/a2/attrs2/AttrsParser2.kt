package io.legado.app.core.a2.attrs2

/**
 * 属性串解析内核（纯计算）。
 *
 * 职责边界：只吃 [String]，不读文件、不接 IO、不持线程；覆盖 key=value 切分、
 * 引号包裹与反斜杠转义、重复键末次写入合并、空值判定。属性串来自标签头或
 * 配置行，本件假定输入已是可解码字符串。
 */
object AttrsParser2 {

    /**
     * 解析一段属性串。
     *
     * @param source 原始属性串（空白分隔多个键值）
     * @return 属性回执；空键 / 整串空白记 INVALID，未闭合引号记 CLAMPED
     */
    fun parse(source: String): Attrs2Result2 {
        if (source.isBlank()) {
            return Attrs2Result2(
                entries = emptyList(),
                map = emptyMap(),
                duplicateKeys = emptyList(),
                emptyKeys = emptyList(),
                mark = Attrs2Mark2.INVALID,
            )
        }

        val entries = mutableListOf<Attr2>()
        val seen = mutableSetOf<String>()
        val duplicateKeys = mutableListOf<String>()
        val emptyKeys = mutableListOf<String>()
        var assumed = false
        var clamped = false
        var invalid = false
        var i = 0
        val n = source.length

        fun skipWs() {
            while (i < n && source[i].isWhitespace()) i++
        }

        while (i < n) {
            skipWs()
            if (i >= n) break
            val keyStart = i
            while (
                i < n && !source[i].isWhitespace() && source[i] != '=' &&
                source[i] != '"' && source[i] != '\''
            ) i++
            val key = source.substring(keyStart, i)
            skipWs()

            if (i < n && source[i] == '=') {
                i++
                skipWs()
                val quote = if (i < n && (source[i] == '"' || source[i] == '\'')) source[i] else '\u0000'
                var valueRaw: String
                var quoted = false
                var clamp = false
                if (quote != '\u0000') {
                    quoted = true
                    i++
                    val vStart = i
                    while (i < n && source[i] != quote) i++
                    clamp = i >= n
                    valueRaw = source.substring(vStart, i)
                    if (!clamp) i++ // 跳过收尾引号
                } else {
                    val vStart = i
                    while (i < n && !source[i].isWhitespace()) i++
                    valueRaw = source.substring(vStart, i)
                }
                val (value, escMark) = QuoteEscape2.decodeQuotedInner(valueRaw)
                val mark = when {
                    key.isEmpty() -> Attrs2Mark2.INVALID
                    clamp -> Attrs2Mark2.CLAMPED
                    escMark == Attrs2Mark2.ASSUMED -> Attrs2Mark2.ASSUMED
                    else -> Attrs2Mark2.PLAIN
                }
                val duplicate = key in seen
                entries.add(Attr2(key = key, value = value, quoted = quoted, duplicate = duplicate, mark = mark))
                if (duplicate && !duplicateKeys.contains(key)) duplicateKeys.add(key)
                seen.add(key)
                if (QuoteEscape2.isEmptyValue(value)) emptyKeys.add(key)
                when (mark) {
                    Attrs2Mark2.INVALID -> invalid = true
                    Attrs2Mark2.CLAMPED -> clamped = true
                    Attrs2Mark2.ASSUMED -> assumed = true
                    Attrs2Mark2.PLAIN -> Unit
                }
            } else {
                // 裸记号：无 `=`，按布尔属性落空值，记 ASSUMED。
                val mark = if (key.isEmpty()) Attrs2Mark2.INVALID else Attrs2Mark2.ASSUMED
                val duplicate = key in seen
                entries.add(Attr2(key = key, value = "", quoted = false, duplicate = duplicate, mark = mark))
                if (duplicate && !duplicateKeys.contains(key)) duplicateKeys.add(key)
                seen.add(key)
                when (mark) {
                    Attrs2Mark2.INVALID -> invalid = true
                    Attrs2Mark2.ASSUMED -> assumed = true
                    else -> Unit
                }
            }
        }

        val map = linkedMapOf<String, String>()
        entries.forEach { map[it.key] = it.value }
        val resultMark = when {
            invalid -> Attrs2Mark2.INVALID
            clamped -> Attrs2Mark2.CLAMPED
            assumed -> Attrs2Mark2.ASSUMED
            else -> Attrs2Mark2.PLAIN
        }
        return Attrs2Result2(
            entries = entries,
            map = map,
            duplicateKeys = duplicateKeys,
            emptyKeys = emptyKeys,
            mark = resultMark,
        )
    }
}
