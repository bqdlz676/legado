package io.legado.app.core.text.layout.texture

/**
 * 质感多层叠加：各层按自身强度加权求和，结果钳到 [-1,1]。本件只做场叠加，
 * 不参与绘制；层与层之间不互相滤波，避免叠三层后糊成一团噪声。
 *
 * 〔加权口径〕sum = Σ strength_i · sample_i；不按强度均值归一——强度总和本身就是
 * 质感浓淡，接线层要靠总量控脏净。求和后统一钳 [-1,1]，单层标量已在层内有界，
 * 越界只来自多层同向叠加。
 * 〔截断口径〕层数超过可注入上限时只取前 [cap] 层，余下列入 [TextureStackResult.droppedCount]
 * 并标 [TextureStackResult.truncated]；上限 ≤0 兜底回默认值，不抛。
 * 〔顺序口径〕叠加按列表顺序加权，同一种子下调换层序会改变结果；接线层固定层序，
 * 滚动 / 重绘不得重排。
 */
object TextureStack {

    /** 默认层数上限；超上限截断，防一页质感场采样次数失控。 */
    const val DEFAULT_MAX_LAYERS: Int = 4

    /**
     * 叠加一批质感层。
     *
     * @param layers 参与叠加的层列表；顺序即加权顺序。
     * @param x 采样 x 坐标。
     * @param y 采样 y 坐标。
     * @param seed 确定性种子。
     * @param maxLayers 可注入层数上限；默认 [DEFAULT_MAX_LAYERS]，≤0 回默认。
     */
    fun stack(
        layers: List<TextureLayer>,
        x: Double,
        y: Double,
        seed: Long,
        maxLayers: Int = DEFAULT_MAX_LAYERS,
    ): TextureStackResult {
        val cap = if (maxLayers >= 1) maxLayers else DEFAULT_MAX_LAYERS
        val dropped = if (layers.size > cap) layers.size - cap else 0
        val kept = if (layers.size > cap) layers.take(cap) else layers

        var weightedSum = 0.0
        for (layer in kept) {
            weightedSum += layer.strength * layer.sampleAt(x, y, seed)
        }
        val value = weightedSum.coerceIn(-1.0, 1.0)
        return TextureStackResult(
            value = value,
            truncated = dropped > 0,
            droppedCount = dropped,
        )
    }
}

/**
 * 叠加回执。
 *
 * @property value 加权求和后钳到 [-1,1] 的标量；空层列表为 0.0。
 * @property truncated 是否有层被上限截断。
 * @property droppedCount 被截断的层数；未截为 0。
 */
data class TextureStackResult(
    val value: Double,
    val truncated: Boolean,
    val droppedCount: Int,
)
