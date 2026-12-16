package io.legado.app.core.text.layout.layer

/**
 * 单字层栈：挂在同一个字形下的全部小字层。
 *
 * 〔为什么栈内有序〕push 按 (side, depth, order) 稳定归位；错开算法只吃有序序列，
 * 不在自己内部重排。侧别先分桶，桶内 depth 浅者在前，同 depth 按 order 小者在前。
 */
class LayerStack {

    private val items = mutableListOf<OverlayLayer>()

    /** 入栈一条层；重复 id 不去重，由上层策略裁决。 */
    fun push(layer: OverlayLayer) {
        val idx = items.indexOfFirst { existing -> COMPARATOR.compare(existing, layer) > 0 }
        if (idx < 0) items.add(layer) else items.add(idx, layer)
    }

    /** 取某侧全部层，按 depth 升序；同 depth 按 order 升序。空侧返回空表。 */
    fun layersOn(side: LayerSide): List<OverlayLayer> =
        items.filter { it.side == side }.sortedWith(COMPARATOR)

    /** 栈内全部层，保持归位序。 */
    val all: List<OverlayLayer> get() = items.toList()

    val size: Int get() = items.size

    fun isEmpty(): Boolean = items.isEmpty()

    companion object {
        private val COMPARATOR = compareBy<OverlayLayer>(
            { it.side.ordinal },
            { it.depth },
            { it.order },
        )
    }
}
