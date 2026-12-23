package io.legado.app.core.novelty.curio.taxonomy

/**
 * 分类树节点（不可变纯数据；不持线程、不碰 IO）。
 *
 * 为什么归 core：器类层级是纯结构规则，可在纯 JVM 下单测；本件只承载字段，
 * 插入 / 去重 / 深度闸在 [TaxonomyTree]，只读遍历在 [TaxonomyQuery]，职责不重叠。
 */
data class TaxonNode(
    /** 节点稳定标识；库内唯一，重复插入走去重分支。 */
    val id: String,
    /** 节点展示名（器类称谓）。 */
    val label: String,
    /** 父节点 id；根节点为 `null`。 */
    val parentId: String?,
    /** 层级深度：根为 0，逐层 +1；深度上限闸在 [TaxonomyTree]。 */
    val depth: Int,
    /** 排序权重：同层排序先按 rank 升序；rank 小者靠前。 */
    val rank: Int,
    /** 直接子节点 id 表；只读派生快照，维护在树件内部。 */
    val children: List<String>,
)
