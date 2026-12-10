package io.legado.app.core.a2.layers2

/**
 * 图层次序节点。
 *
 * @param id 层次标识
 * @param z 层级序值；大者压在上层
 */
data class LayerNode(
    val id: String,
    val z: Int,
)

/** 图层次序编排器：按 z 升序排层，同 z 保持输入先后。 */
object Order {

    /**
     * 返回按 z 升序排列的层次清单。
     *
     * 排序取稳定算法：同 z 不按 id 或哈希二次打乱，先登记的留在前面，保证两次调用同输入
     * 得同输出；上层叠放与命中测试都依赖这条确定性。
     */
    fun sort(nodes: List<LayerNode>): List<LayerNode> = nodes.sortedBy { it.z }
}
