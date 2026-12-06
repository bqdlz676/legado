package io.legado.app.core.novelty.curio.taxonomy

/**
 * 分类树插入回执（封闭分支；不抛异常、不返 `null`）。
 *
 * 为什么 sealed：插入结果必须穷尽——已插入 / 重复 / 超深 / 父缺失 / 非法节点五类之外
 * 不留暗态；上层按分支处理，超限与缺父均带原因串交接线层落错误态，不静默丢节点。
 */
sealed class TaxonomyInsertResult {

    /** 已插入：新节点见 [node]。 */
    data class Inserted(val node: TaxonNode) : TaxonomyInsertResult()

    /** 重复：库内已存在同 id 节点，既有节点 id 见 [existingId]。 */
    data class Duplicate(val existingId: String, val reason: String) : TaxonomyInsertResult()

    /** 超深：新节点深度 [depth] 超过上限 [maxDepth]；不插入，防层级失控。 */
    data class DepthOverflow(
        val id: String,
        val depth: Int,
        val maxDepth: Int,
        val reason: String,
    ) : TaxonomyInsertResult()

    /** 父缺失：指定父节点 [parentId] 不在库内；不插入，防悬空引用。 */
    data class MissingParent(val id: String, val parentId: String, val reason: String) :
        TaxonomyInsertResult()

    /** 非法节点：id / 标签为空或纯空白；不插入，留原因串供定位坏数据。 */
    data class IllegalNode(val id: String, val reason: String) : TaxonomyInsertResult()
}
