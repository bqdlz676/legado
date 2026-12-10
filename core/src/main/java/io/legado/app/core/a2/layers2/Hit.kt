package io.legado.app.core.a2.layers2

/**
 * 参与命中测试的层次节点。
 *
 * @param id 层次标识
 * @param z 层级序值；大者在上
 * @param opaque 是否非透明；透明层不承接命中，只向下穿透
 */
data class HitNode(
    val id: String,
    val z: Int,
    val opaque: Boolean,
)

/**
 * 命中结果快照。
 *
 * @param hit 是否落到某一非透明层
 * @param empty 清单为空或全部透明，没有可承接的层
 * @param layer 命中的层；未命中为 null
 */
data class HitResult(
    val hit: Boolean,
    val empty: Boolean,
    val layer: HitNode?,
)

/** 命中测试器：自顶向下取首个非透明层，透明层穿透不承接。 */
object Hit {

    /**
     * 在 [nodes] 中找最上层的非透明层。
     *
     * 遍历序按 z 降序、稳定排序：同 z 保持输入先后，先列出的先被考察；全部透明或清单为空
     * 标 empty，hit=false 且 layer=null，不返回一个透明层冒充命中。
     */
    fun firstOpaque(nodes: List<HitNode>): HitResult {
        if (nodes.isEmpty()) {
            return HitResult(hit = false, empty = true, layer = null)
        }
        val topDown = nodes.sortedByDescending { it.z }
        val first = topDown.firstOrNull { it.opaque }
        return if (first == null) {
            HitResult(hit = false, empty = true, layer = null)
        } else {
            HitResult(hit = true, empty = false, layer = first)
        }
    }
}
