package io.legado.app.core.a2.jsonfix2

/**
 * 路径取值结果。
 *
 * @param value 命中节点的值；JSON null 时 value 为 null 且 notFound 为假
 * @param notFound 路径不存在：缺键、下标越界、节点类型不符，均不抛异常
 */
data class PathResult(
    val value: Any?,
    val notFound: Boolean,
)

/**
 * JSON 路径取值器：点号与下标混用，如 `a.b[0].c[2].name`。
 *
 * 为什么取值不抛异常：采集链路里路径漂移是常态，缺一层不应中断整条取值；
 * 每一层走不通都落 notFound，由上层决定降级文案，内核只负责安全落空。
 */
object JsonPath {

    /** 路径段：对象键或数组下标。 */
    private sealed interface Segment {
        data class Key(val name: String) : Segment
        data class Index(val index: Int) : Segment
    }

    /**
     * 按路径在已解码的嵌套结构上取值。
     *
     * @param root 根节点：Map 对应对象、List 对应数组
     * @param path 点号 + 下标混用路径；空白判 notFound
     */
    fun get(root: Any?, path: String?): PathResult {
        if (path.isNullOrBlank()) return PathResult(null, notFound = true)
        val segments = tokenize(path) ?: return PathResult(null, notFound = true)

        var current: Any? = root
        for (segment in segments) {
            when (segment) {
                is Segment.Key -> {
                    val map = current as? Map<*, *> ?: return PathResult(null, notFound = true)
                    if (!map.containsKey(segment.name)) return PathResult(null, notFound = true)
                    current = map[segment.name]
                }
                is Segment.Index -> {
                    val list = current as? List<*> ?: return PathResult(null, notFound = true)
                    if (segment.index < 0 || segment.index >= list.size) {
                        return PathResult(null, notFound = true)
                    }
                    current = list[segment.index]
                }
            }
        }
        return PathResult(current, notFound = false)
    }

    /**
     * 词法拆分路径。括号内必须是非负整数；括号未闭合或非数字判非法路径，返 null。
     */
    private fun tokenize(path: String): List<Segment>? {
        val out = mutableListOf<Segment>()
        var i = 0
        val n = path.length
        while (i < n) {
            when {
                path[i] == '.' -> {
                    i++
                    if (i >= n) return null
                }
                path[i] == '[' -> {
                    i++
                    val start = i
                    while (i < n && path[i].isDigit()) i++
                    if (i == start || i >= n || path[i] != ']') return null
                    out.add(Segment.Index(path.substring(start, i).toInt()))
                    i++
                }
                else -> {
                    val start = i
                    while (i < n && path[i] != '.' && path[i] != '[') i++
                    out.add(Segment.Key(path.substring(start, i)))
                }
            }
        }
        return out.ifEmpty { null }
    }
}
