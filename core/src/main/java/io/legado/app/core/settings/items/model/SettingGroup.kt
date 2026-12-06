package io.legado.app.core.settings.items.model

/**
 * 设置分组：组内项有序，重名拒绝（纯 JVM 不可变）。
 *
 * 为什么顺序保留：设置页按声明顺序渲染、检索结果按输入序号稳定排序，顺序是有语义的；
 * 因此内部用 List 而不是 Map。重名在构造期与追加时双重拒绝，避免两条记录抢同一个键名。
 *
 * @param id 分组标识（非空白）；组内每项的 [SettingKey.group] 必须与它一致。
 * @param title 分组中文标题（非空白），供检索与界面展示。
 * @param items 组内项清单；顺序即展示序；项名不得重复。
 */
data class SettingGroup(
    val id: String,
    val title: String,
    val items: List<SettingItem>,
) {
    init {
        require(id.isNotBlank()) { "SettingGroup.id 禁空白" }
        require(title.isNotBlank()) { "SettingGroup.title 禁空白" }
        val seen = mutableSetOf<String>()
        items.forEach { item ->
            require(item.key.group == id) {
                "项 ${item.key.path} 不属于分组 $id"
            }
            require(seen.add(item.key.name)) {
                "组内重名: ${item.key.name}"
            }
        }
    }

    /** 项数量。 */
    fun size(): Int = items.size

    /** 按键名查项；无命中返回 null，不抛异常。 */
    fun find(name: String): SettingItem? = items.firstOrNull { it.key.name == name }

    /** 项名是否已被占用；追加前由 [plus] 与外部调用方复用。 */
    fun containsName(name: String): Boolean = items.any { it.key.name == name }

    /**
     * 追加一项返回新组；重名拒绝（构造器口径一致）。不修改原组。
     * @throws IllegalArgumentException 新项与组内项重名，或不属于本分组。
     */
    fun plus(item: SettingItem): SettingGroup {
        require(item.key.group == id) { "项 ${item.key.path} 不属于分组 $id" }
        require(!containsName(item.key.name)) { "组内重名: ${item.key.name}" }
        return copy(items = items + item)
    }
}
