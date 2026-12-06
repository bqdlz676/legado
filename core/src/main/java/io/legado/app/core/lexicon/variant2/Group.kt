package io.legado.app.core.lexicon.variant2

/** 归并回执：MERGED 跨簇合并；CYCLE 两端已同簇（新边闭合为环）；REJECTED 脏输入。 */
enum class LinkResult { MERGED, CYCLE, REJECTED }

/**
 * 异体簇并查集：沿传递关系归并同一簇；路径压缩，不递归深扫，遇环只计数不爆栈。
 *
 * 口径：
 * - link(a,b)：两端不在同一簇则合并；已同簇说明新边闭合环，记 cycleCount。
 * - 自环 a==b、空串判 REJECTED，不入集、不计环。
 * - 簇成员查询走根代表元；根名取首次入集的字符，不随合并改名。
 */
class VariantGroup2 {

    private val parent = mutableMapOf<String, String>()
    private val depth = mutableMapOf<String, Int>()

    /** 闭合环的累计次数。 */
    var cycleCount = 0
        private set

    private fun ensure(x: String) {
        if (!parent.containsKey(x)) {
            parent[x] = x
            depth[x] = 0
        }
    }

    /** 迭代式找根并路径压缩；不递归，链再长也不爆栈。 */
    private fun find(x: String): String {
        var cur = x
        while (parent[cur] != cur) {
            parent[cur] = parent[parent[cur]!!]!!
            cur = parent[cur]!!
        }
        return cur
    }

    /** 归并两字所在簇；回执区分跨簇合并与成环。 */
    fun link(a: String, b: String): LinkResult {
        if (a.isBlank() || b.isBlank() || a == b) return LinkResult.REJECTED
        ensure(a)
        ensure(b)
        val ra = find(a)
        val rb = find(b)
        if (ra == rb) {
            cycleCount++
            return LinkResult.CYCLE
        }
        val da = depth[ra] ?: 0
        val db = depth[rb] ?: 0
        when {
            da < db -> parent[ra] = rb
            da > db -> parent[rb] = ra
            else -> {
                parent[rb] = ra
                depth[ra] = da + 1
            }
        }
        return LinkResult.MERGED
    }

    /** 查根代表元；未入集返 null。 */
    fun rootOf(x: String): String? = if (parent.containsKey(x)) find(x) else null

    /** 取某字所在簇全部成员（排序后）；未入集返空表。 */
    fun clusterOf(x: String): List<String> {
        val root = rootOf(x) ?: return emptyList()
        return parent.keys.filter { find(it) == root }.sorted()
    }

    /** 全部簇，每簇成员排序。 */
    fun clusters(): List<List<String>> =
        parent.keys.groupBy { find(it) }.values.map { it.sorted() }

    /** 已入集字数。 */
    fun size(): Int = parent.size
}
