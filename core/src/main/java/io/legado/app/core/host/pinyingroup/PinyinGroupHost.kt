package io.legado.app.core.host.pinyingroup

/**
 * 首字母分组 Host：一组条目索引串 -> 按首字母 A–Z 与 '#' 分组。
 * 规则：
 * - 首字符为 ASCII 字母归入对应大写字母组；其余（数字、标点、空白、未收录汉字）归入 '#'；
 * - 组内成员按字典序升序排列；分组输出顺序为 A..Z，'#' 置末；
 * - 纯 JVM 字符遍历，不用正则，不取系统时间，不依赖其他包。
 */
class PinyinGroupHost {

    /**
     * 执行分组。
     * @param entries 条目索引串列表
     * @param nowMs   调用时刻毫秒戳，由外层传入
     */
    fun group(entries: List<String>, nowMs: Long): PinyinGroupState {
        if (entries.isEmpty()) {
            return PinyinGroupState.Empty(reason = "条目列表为空", nowMs = nowMs)
        }
        val buckets = LinkedHashMap<Char, MutableList<String>>()
        var unmatched = 0
        entries.forEach { entry ->
            val key = groupKey(entry)
            if (key == '#') unmatched += 1
            val bucket = buckets[key] ?: mutableListOf<String>().also { buckets[key] = it }
            bucket.add(entry)
        }
        val groups = orderedKeys().mapNotNull { letter ->
            val list = buckets[letter] ?: return@mapNotNull null
            val ordered = list.sorted()
            PinyinGroup(letter = letter, members = list, count = list.size, ordered = ordered)
        }
        val total = entries.size
        return if (unmatched == 0) {
            PinyinGroupState.Ready(
                groups = groups,
                groupCount = groups.size,
                total = total,
                nowMs = nowMs
            )
        } else {
            PinyinGroupState.Degraded(
                groups = groups,
                groupCount = groups.size,
                total = total,
                unmatched = unmatched,
                nowMs = nowMs
            )
        }
    }

    /** 取条目首字符归组；空串首字符不存在，直接归入 '#' */
    private fun groupKey(entry: String): Char {
        if (entry.isEmpty()) return '#'
        val first = entry[0]
        return when {
            first in 'A'..'Z' -> first
            first in 'a'..'z' -> first - 32
            else -> '#'
        }
    }

    /** 输出键序：A..Z 后接 '#' */
    private fun orderedKeys(): List<Char> {
        val keys = mutableListOf<Char>()
        var code = 'A'.code
        while (code <= 'Z'.code) {
            keys.add(code.toChar())
            code += 1
        }
        keys.add('#')
        return keys
    }
}
