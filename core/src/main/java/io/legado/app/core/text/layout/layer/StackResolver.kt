package io.legado.app.core.text.layout.layer

/**
 * 单条层的解析结果。
 *
 * [offsetPx] 距字面最终偏移（像素，沿所在侧轴向）；被裁层记 0。
 * [shifted] 名义位置被占住、按「已占最大外沿 + 间隙」外推过。
 * [dropped] 被共存规则让位或被容量上限裁掉，不上屏。
 */
data class ResolvedLayer(
    val layer: OverlayLayer,
    val offsetPx: Float,
    val shifted: Boolean,
    val dropped: Boolean,
)

/**
 * 单字解析结果：全部层的解析快照、互斥消解次数、输入层数。
 *
 * 〔口径〕inputCount 为入栈层数；resolved 含存活与被裁两类，按 dropped 区分。
 */
data class CharResolution(
    val resolved: List<ResolvedLayer>,
    val mutexResolved: Int,
    val inputCount: Int,
)

/**
 * 错开算法：先按共存规则裁决互斥，再分桶错开落位；单侧厚度超上限时
 * 按 order 反向裁掉最低优先级层。
 *
 * 〔为什么分两段〕互斥裁决决定「谁有资格占位」，错开决定「活下来的各落多远」；
 * 两段拆开，规则可注入、错开量可单独复算，互不耦合。
 */
object StackResolver {

    /** 偏移比较容差：名义起点与实际起点之差小于它不算外推，避免浮点抖动误标 shifted。 */
    private const val EPS: Float = 1e-4f

    /**
     * @param stack 单字层栈；空栈安全返回空解析。
     * @param charWidthPx 单字宽像素；depth / thickness 都按它折算成像素。
     * @param gapPx 同侧相邻层外推间隙（像素）。
     * @param maxThicknessPx 单侧可占厚度上限（像素）；超出即裁最低优先级层。
     * @param policy 共存规则；默认 [DefaultLayerPolicy]，可注入覆盖。
     */
    fun resolve(
        stack: LayerStack,
        charWidthPx: Float,
        gapPx: Float,
        maxThicknessPx: Float,
        policy: LayerPolicy = DefaultLayerPolicy,
    ): CharResolution {
        val input = stack.all
        if (input.isEmpty()) return CharResolution(emptyList(), mutexResolved = 0, inputCount = 0)

        // 第一段：共存裁决，互斥对按规则让位；非共存裁决计入互斥消解次数。
        val kept = mutableListOf<OverlayLayer>()
        val mutexResolved = applyPolicy(input, kept, policy)

        // 第二段：容量超限先裁层，再对幸存者错开落位。
        val survivors = kept.toMutableList()
        pruneOverCapacity(survivors, charWidthPx, maxThicknessPx)

        val placed = placeSurvivors(survivors, charWidthPx, gapPx)
        val survivorIds = survivors.map { it.id }.toSet()
        val resolved = placed.toMutableList()
        for (layer in input) {
            if (layer.id in survivorIds) continue
            resolved.add(ResolvedLayer(layer, offsetPx = 0f, shifted = false, dropped = true))
        }
        return CharResolution(resolved, mutexResolved, input.size)
    }

    /** 逐条入栈比对：冲突对按裁决结果去留；返回发生互斥消解的对数。 */
    private fun applyPolicy(
        input: List<OverlayLayer>,
        kept: MutableList<OverlayLayer>,
        policy: LayerPolicy,
    ): Int {
        var mutex = 0
        for (cand in input) {
            var dropCandidate = false
            val removed = mutableListOf<OverlayLayer>()
            for (existing in kept) {
                when (policy.decide(existing, cand)) {
                    PolicyDecision.KEEP_BOTH -> Unit
                    PolicyDecision.KEEP_A -> {
                        dropCandidate = true
                        mutex++
                    }
                    PolicyDecision.KEEP_B -> {
                        removed.add(existing)
                        mutex++
                    }
                    PolicyDecision.KEEP_NEWER -> {
                        mutex++
                        if (cand.stamp > existing.stamp) removed.add(existing) else dropCandidate = true
                    }
                }
            }
            if (removed.isNotEmpty()) kept.removeAll(removed)
            if (!dropCandidate) kept.add(cand)
        }
        return mutex
    }

    /** 单侧占用超上限时，按 order 反向裁最低优先级（同 order 取旧者），直到放回限内。 */
    private fun pruneOverCapacity(
        survivors: MutableList<OverlayLayer>,
        charWidthPx: Float,
        maxThicknessPx: Float,
    ) {
        for (side in LayerSide.values()) {
            val bucket = survivors.filter { it.side == side }.toMutableList()
            while (bucket.isNotEmpty() && measureOuter(bucket, charWidthPx) > maxThicknessPx) {
                val victim = bucket.minWith(compareBy({ it.order }, { it.stamp }))
                bucket.remove(victim)
                survivors.remove(victim)
            }
        }
    }

    /** 按错开后的外沿量算单侧占用厚度（像素）：名义区间首尾相接后的最大外沿。 */
    private fun measureOuter(bucket: List<OverlayLayer>, charWidthPx: Float): Float {
        var outer = 0f
        for (layer in bucket.sortedWith(compareBy({ it.depth }, { it.order }))) {
            outer = maxOf(outer, layer.depth * charWidthPx + layer.thickness * charWidthPx)
        }
        return outer
    }

    /** 幸存者分桶落位：名义起点被占住时，按「已占最大外沿 + 间隙」外推并标 shifted。 */
    private fun placeSurvivors(
        survivors: List<OverlayLayer>,
        charWidthPx: Float,
        gapPx: Float,
    ): List<ResolvedLayer> {
        val out = mutableListOf<ResolvedLayer>()
        for (side in LayerSide.values()) {
            val bucket = survivors.filter { it.side == side }
            var outer = 0f
            for (layer in bucket.sortedWith(compareBy({ it.depth }, { it.order }))) {
                val nominalStart = layer.depth * charWidthPx
                val thicknessPx = layer.thickness * charWidthPx
                val start = maxOf(nominalStart, outer + gapPx)
                val shifted = start > nominalStart + EPS
                outer = start + thicknessPx
                out.add(ResolvedLayer(layer, start, shifted, dropped = false))
            }
        }
        return out
    }
}
