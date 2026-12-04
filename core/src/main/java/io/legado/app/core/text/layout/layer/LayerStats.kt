package io.legado.app.core.text.layout.layer

/**
 * 层叠统计：层数、外推次数、裁层次数、互斥消解次数、单字最大层数。
 *
 * 〔口径〕层数按输入入栈数计；外推 / 裁层按解析快照标记回算；
 * 空样本全零，不拿空除。统计只读快照，不回写解析结果。
 */
data class LayerStats(
    val layerCount: Int,
    val shiftedCount: Int,
    val droppedCount: Int,
    val mutexCount: Int,
    val maxLayersPerChar: Int,
) {

    companion object {

        /** 汇总一组单字解析结果；空列表给全零统计，不抛空指针。 */
        fun summarize(results: List<CharResolution>): LayerStats {
            if (results.isEmpty()) return LayerStats(0, 0, 0, 0, 0)
            var layers = 0
            var shifted = 0
            var dropped = 0
            var mutex = 0
            var maxPerChar = 0
            for (result in results) {
                layers += result.inputCount
                shifted += result.resolved.count { it.shifted }
                dropped += result.resolved.count { it.dropped }
                mutex += result.mutexResolved
                maxPerChar = maxOf(maxPerChar, result.inputCount)
            }
            return LayerStats(layers, shifted, dropped, mutex, maxPerChar)
        }
    }
}

