package io.legado.app.core.i18n.text

/**
 * 点分键层级拆分件：段列表、深度、首段 / 末段、父键与父子归属判断。
 *
 * 为什么独立成件：规范化产出的点分键需要层级视图供菜单树 / 命名空间归并使用；
 * 拆分规则集中在本件，避免各处手写 `split('.')` 口径不一。纯 JVM 纯函数。
 *
 * 边界：空段（连续点、首尾点）滤除；拆出为空层级时 [first]/[last]/[parent]
 * 均为 null，由调用方判空收口，不抛异常。
 */
object TextKeyHierarchy {

    /** 层级视图：[segments] 有效段；[depth] 段数；[first]/[last] 首尾段（空层级为 null）；
     *  [parent] 父键（末段之前的点分键，单段键为 null）。 */
    data class Hierarchy(
        val segments: List<String>,
        val depth: Int,
        val first: String?,
        val last: String?,
        val parent: String?,
    )

    /** 拆分入口：按点切段并滤除空段；空层级返回全 null 视图。 */
    fun parse(key: String): Hierarchy {
        val segments = key.split('.').filter { it.isNotEmpty() }
        if (segments.isEmpty()) {
            return Hierarchy(emptyList(), 0, null, null, null)
        }
        val parent = if (segments.size <= 1) null else segments.dropLast(1).joinToString(".")
        return Hierarchy(
            segments = segments,
            depth = segments.size,
            first = segments.first(),
            last = segments.last(),
            parent = parent,
        )
    }

    /** 父键便捷取口：单段键 / 空层级返回 null。 */
    fun parentOf(key: String): String? = parse(key).parent

    /**
     * 父子归属判断：child 深度必须严格大于 parent，且前 parent.depth 段逐段相等；
     * 任一侧空层级返回 false，不做模糊前缀匹配。
     */
    fun isChildOf(child: String, parent: String): Boolean {
        val childHierarchy = parse(child)
        val parentHierarchy = parse(parent)
        if (childHierarchy.segments.isEmpty() || parentHierarchy.segments.isEmpty()) return false
        if (childHierarchy.depth <= parentHierarchy.depth) return false
        return childHierarchy.segments.take(parentHierarchy.depth) == parentHierarchy.segments
    }
}
