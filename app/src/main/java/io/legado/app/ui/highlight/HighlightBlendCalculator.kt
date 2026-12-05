package io.legado.app.ui.highlight

import java.util.Comparator

/**
 * WB261 · 透明度乘性叠算与色阶归并纯函数归约器（普通 JVM 可测，零平台依赖）。
 *
 * 〔规则口径〕
 * - 层数为零 → [BlendRejectReason.EMPTY_STACK]；层数 > [HighlightBlendLimits.MAX_BLEND_LAYERS]
 *   → [BlendRejectReason.EXCEEDS_CAPACITY]，整批拒绝、不裁切后段；
 * - 逐层校验：`opacity < 0` → [BlendRejectReason.OPACITY_NEGATIVE]；`opacity > 1` →
 *   [BlendRejectReason.OPACITY_OUT_OF_RANGE]；档键不在冻结表 →
 *   [BlendRejectReason.TIER_UNKNOWN]；按输入次序取首个违规层留痕；
 * - 合成不透明度：`A = 1 − ∏(1 − aᵢ)`；乘法可交换，结果与遍历次序无关；
 * - 饱和：`A ≥ 1 − OPAQUE_EPSILON` 落 [HighlightBlendState.Saturated]，否则
 *   [HighlightBlendState.Composite]；
 * - 生效档归并：先按表内 rank 降序，并列按本层不透明度降序，再并列按输入下标升序（确定序，
 *   不依赖 hash 遍历序）；
 * - 幂等：同输入两次归约逐字段一致；不读时钟 / 网络 / 平台句柄，不抛业务异常，不就地改动入参。
 *
 * 〔纯度边界〕本件不执行真正的库内着色、不接持久化、不碰 Compose 与视图对象；区间解析、
 * 层归组、跨页偏移均归外层对应件，本件只产出叠合结果与生效档。
 */
object HighlightBlendCalculator {

    /**
     * 归约主入口：按事件分发到叠合校验与计算路径；拒绝态原样落在终态内。
     *
     * @param event 本次叠合输入；无内存态，不携带上一态快照。
     * @return 叠合成立态（未饱和 / 饱和）或拒绝态；禁 `null` 兜底。
     */
    fun blend(event: HighlightBlendEvent.Blend): HighlightBlendState {
        val layers = event.layers
        validate(layers)?.let { return it }

        val composite = compositeOpacity(layers)
        val tierKey = resolveTier(layers)
        val contributions = layers.toList()

        return if (composite >= 1.0 - HighlightBlendLimits.OPAQUE_EPSILON) {
            HighlightBlendState.Saturated(
                tierKey = tierKey,
                compositeOpacity = 1.0,
                layerCount = layers.size,
                contributions = contributions,
            )
        } else {
            HighlightBlendState.Composite(
                tierKey = tierKey,
                compositeOpacity = composite,
                layerCount = layers.size,
                contributions = contributions,
            )
        }
    }

    /**
     * 入口校验：空集、超上限、逐层透明度与档键；首个违规即返回拒绝态，后续层不再校验。
     *
     * @return 拒绝态；全部通过返回 `null`（此处 `null` 仅为内部校验出口，不对外暴露可空契约）。
     */
    private fun validate(layers: List<BlendLayer>): HighlightBlendState.Rejected? {
        if (layers.isEmpty()) {
            return rejected(
                BlendRejectReason.EMPTY_STACK,
                "叠合层数为零，无任何可叠合层",
            )
        }
        if (layers.size > HighlightBlendLimits.MAX_BLEND_LAYERS) {
            return rejected(
                BlendRejectReason.EXCEEDS_CAPACITY,
                "叠合层数 ${layers.size} 超过上限 ${HighlightBlendLimits.MAX_BLEND_LAYERS}，整批拒绝不裁切",
            )
        }
        layers.forEachIndexed { index, layer ->
            when {
                layer.opacity < 0.0 -> return rejected(
                    BlendRejectReason.OPACITY_NEGATIVE,
                    "第 $index 层透明度 ${layer.opacity} 为负，不夹到 0",
                )
                layer.opacity > 1.0 -> return rejected(
                    BlendRejectReason.OPACITY_OUT_OF_RANGE,
                    "第 $index 层透明度 ${layer.opacity} 越出上界 1，不夹到 1",
                )
                tierRank(layer.tierKey) == null -> return rejected(
                    BlendRejectReason.TIER_UNKNOWN,
                    "色阶档键 ${layer.tierKey} 不在冻结五档表内，不就近取相邻档",
                )
            }
        }
        return null
    }

    /** 乘性叠合：`A = 1 − ∏(1 − aᵢ)`；输入已通过 [validate]。 */
    private fun compositeOpacity(layers: List<BlendLayer>): Double {
        var residual = 1.0
        layers.forEach { layer -> residual *= 1.0 - layer.opacity }
        return 1.0 - residual
    }

    /**
     * 生效档归并：rank 降序 → 不透明度降序 → 输入下标升序；三者确定序逐键打破并列。
     * 输入已通过 [validate]，档键均可在表内查到 rank。
     */
    private fun resolveTier(layers: List<BlendLayer>): String {
        // Comparator 契约：compare(a, b) 返回负值表示 a 小于 b；maxWithOrNull 取最大者。
        // rank / 不透明度数值大者在前，并列按输入下标升序取首现。
        val winner = layers.indices.maxWithOrNull(
            Comparator { a, b ->
                val rankCmp = (tierRank(layers[a].tierKey) ?: 0)
                    .compareTo(tierRank(layers[b].tierKey) ?: 0)
                if (rankCmp != 0) return@Comparator rankCmp
                val opacityCmp = layers[a].opacity.compareTo(layers[b].opacity)
                if (opacityCmp != 0) return@Comparator opacityCmp
                a.compareTo(b)
            },
        )
        return layers[winner!!].tierKey
    }

    /** 查档表 rank；未登记返回 `null`，由校验分支显式拒绝。 */
    private fun tierRank(key: String): Int? =
        HighlightBlendLimits.TIER_TABLE.firstOrNull { it.key == key }?.rank

    private fun rejected(reason: BlendRejectReason, message: String): HighlightBlendState.Rejected =
        HighlightBlendState.Rejected(reason = reason, message = message)
}
