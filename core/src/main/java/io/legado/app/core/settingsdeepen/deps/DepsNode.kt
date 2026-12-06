package io.legado.app.core.settingsdeepen.deps

/**
 * 依赖图节点：一个设置项及其直接下级子项清单（纯 JVM 不可变，零平台依赖）。
 *
 * 为什么节点自持直接下级而不是只挂边：建图、拓扑、级联三处都要按「父 → 直接子」遍历；
 * 节点表负责键存在性与分类归属，边表负责方向，两者分开核对，避免一处改名两处失同步。
 *
 * @param key 项键全限定名 `group.name`；非空白，作为节点在图内的唯一标识。
 * @param category 所属分类标识；供分组重置 / 界面分区复用，非空白。
 * @param directChildren 直接下级键清单；顺序即声明顺序，不做去重（重复由建图层判废）。
 */
data class DepsNode(
    val key: String,
    val category: String,
    val directChildren: List<String>,
) {
    init {
        // 空白键无法回源定位，构造期拒绝；与 items/model 的 SettingKey 同口径。
        require(key.isNotBlank()) { "DepsNode.key 禁空白: [$key]" }
        require(category.isNotBlank()) { "DepsNode.category 禁空白: [$category]" }
    }

    /** 直接下级数量；级联遍历时的叶子判定依据。 */
    fun childCount(): Int = directChildren.size
}
