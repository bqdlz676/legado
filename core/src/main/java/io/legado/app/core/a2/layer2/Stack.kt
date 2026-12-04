package io.legado.app.core.a2.layer2

/**
 * 图层条目：z 序决定绘制先后，alpha 为不透明度，visible 控制是否参与合成。
 *
 * 为什么 id 用字符串而不是整数句柄：上层图层清单来自书签/批注/书库等不同来源，
 * 整数句柄需要额外分配器；纯数值内核不持有句柄表，字符串身份即可对账回源。
 */
data class Layer(
    val id: String,
    val z: Double,
    val alpha: Double = 1.0,
    val visible: Boolean = true,
)

/**
 * 排序后的单层回执。
 *
 * @param tied 与至少另一层 z 相等；同 z 内部按原始插入序排列（稳定）
 * @param invalid z 非有限值（NaN/±∞），不参与 z 序，统一置栈底
 */
data class StackEntry(
    val layer: Layer,
    val tied: Boolean,
    val invalid: Boolean,
)

/**
 * 图层栈排序帧。
 *
 * @param entries 自栈顶向栈底排列；invalid 层恒在有效层之后
 * @param tieCount 标 tied 的条目数
 * @param invalidCount 标 invalid 的条目数
 */
data class StackFrame(
    val entries: List<StackEntry>,
    val tieCount: Int,
    val invalidCount: Int,
)

/**
 * 图层 z 序编排器。
 *
 * 为什么 tie 只按 z 相等判定、不把 alpha/可见性纳入次序：同 z 叠放的视觉次序应由
 * 插入序兜底，混入不透明度会让同批图层的相对位置随透明度调整漂移，重排不可复现。
 */
object LayerStack {

    fun arrange(layers: List<Layer>): StackFrame {
        val finite = mutableListOf<Pair<Int, Layer>>()
        val invalid = mutableListOf<Pair<Int, Layer>>()
        layers.forEachIndexed { index, layer ->
            if (layer.z.isFinite()) finite.add(index to layer) else invalid.add(index to layer)
        }
        // 同 z 分组：组内条目数 >1 即标 tied；分组在排序前做，避免排序后再回溯配对。
        val tiedZs = finite.groupBy { it.second.z }.filterValues { it.size > 1 }.keys
        val sortedFinite = finite.sortedWith(compareBy({ it.second.z }, { it.first }))
        // invalid 层之间同样保留插入序，栈底次序才可预期。
        val sortedInvalid = invalid.sortedBy { it.first }
        val entries = (sortedFinite + sortedInvalid).map { (_, layer) ->
            StackEntry(
                layer = layer,
                tied = layer.z in tiedZs,
                invalid = !layer.z.isFinite(),
            )
        }
        return StackFrame(
            entries = entries,
            tieCount = entries.count { it.tied },
            invalidCount = entries.count { it.invalid },
        )
    }
}
