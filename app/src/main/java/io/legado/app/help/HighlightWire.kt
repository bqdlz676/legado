package io.legado.app.help

import io.legado.app.ui.highlight.BlendLayer
import io.legado.app.ui.highlight.CrossPageHighlightMerger
import io.legado.app.ui.highlight.CrossPageHighlightState
import io.legado.app.ui.highlight.HighlightBlendCalculator
import io.legado.app.ui.highlight.HighlightBlendEvent
import io.legado.app.ui.highlight.HighlightBlendState
import io.legado.app.ui.highlight.HighlightPageFragment

/**
 * W899 · 阅读页高亮计算路径与高亮域纯机器之间的接线桥：纯 Kotlin、零平台依赖，
 * 把阅读页喂来的页片段 / 重叠图层转交 [CrossPageHighlightMerger] 与
 * [HighlightBlendCalculator]，再把终态折回阅读页可用的 [HighlightStyle]。
 *
 * 为什么存在：高亮域的跨页合并器、混色归约器此前没有阅读页调用方，属死代码；
 * 本桥是阅读页高亮计算路径上唯一直接引用这两件机器的位置，区间命中仍归
 * [HighlightMatcher]，本件只做「片段归一 → 机器归约 → 样式折回」。
 *
 * 〔纯度边界〕本件不碰视图、不碰持久化、不读时钟；透明度来自样式 fill / textColor 的
 * ARGB alpha，档位键缺省落最低档 `text-tertiary`，未知档由计算器入口显式拒绝。
 */
object HighlightWire {

    /**
     * 一列命中同一正文位置的高亮：样式 + 可选档位键 + 可选不透明度。
     *
     * @property style 本层样式；档位键 / 不透明度缺省时由本桥从样式颜色推导。
     * @property tierKey 冻结五档 token；null 时落 [DEFAULT_TIER]。
     * @property opacity 本层不透明度 [0,1]；null 时取颜色 alpha / 255。
     */
    data class HitStyle(
        val style: HighlightStyle,
        val tierKey: String? = null,
        val opacity: Double? = null,
    )

    /**
     * 一条高亮在某一页上的切片：页码（1 起始）、页内起止偏移与本页原文。
     */
    data class PageSlice(
        val page: Int,
        val start: Int,
        val end: Int,
        val text: String,
    )

    /** 缺省档位：样式未携带档位键时落最低档，避免自造表外档键。 */
    const val DEFAULT_TIER: String = "text-tertiary"

    /**
     * 跨页合并入口：把阅读页收集的页片段交给跨页合并器做连续性核对与首尾直拼。
     *
     * @param slices 同一高亮在可视窗口内各页的切片；顺序任意，合并器内部确定性定序。
     * @return 合并 / 缺口 / 拒绝三态之一；消费方按分支穷尽，禁 null 兜底。
     */
    fun reconcile(slices: List<PageSlice>): CrossPageHighlightState =
        CrossPageHighlightMerger.merge(
            slices.map { HighlightPageFragment(it.page, it.start, it.end, it.text) }
        )

    /**
     * W911 · 同窗多组跨页切片分组核对：每条 [HighlightMatcher.Range] 各自保留合并终态，
     * 后组结果不再覆盖先组；只核对跨 ≥2 页的组，单片组不入结果。
     *
     * 为什么用 Map 而不是单值：可视窗口内可能同时存在两条以上跨页高亮，批注 / 摘录路径
     * 将来按 Range 取各自的 Merged / HasGap / Rejected 终态；单值后写覆盖会让先处理组
     * 的终态永久丢失。消费方按 Range 查询，穷尽三分支，禁 null 兜底。
     *
     * @param slices 窗口内各页切片，携带所属 Range；顺序任意。
     * @return Range → 终态映射；无跨页组时返空 Map，不返 null。
     */
    fun reconcileGroups(
        slices: List<Pair<HighlightMatcher.Range, PageSlice>>
    ): Map<HighlightMatcher.Range, CrossPageHighlightState> {
        val groups = slices.groupBy({ it.first }, { it.second })
        val out = LinkedHashMap<HighlightMatcher.Range, CrossPageHighlightState>()
        for ((range, groupSlices) in groups) {
            if (groupSlices.size < 2) continue
            out[range] = reconcile(groupSlices)
        }
        return out
    }

    /**
     * 混色归约入口：把重叠图层交给混色计算器做乘性叠合与生效档归并。
     */
    fun blend(layers: List<BlendLayer>): HighlightBlendState =
        HighlightBlendCalculator.blend(HighlightBlendEvent.Blend(layers))

    /**
     * 列级样式裁决：零命中 → null；单命中 → 原样归一；多命中 → 先走混色归约，
     * 生效档对应层为基底，合成不透明度折到其 fill / textColor alpha，其余层只补
     * 装饰通道；计算器拒绝时回退通道归并，不回退默认色。
     */
    fun resolveColumn(hits: List<HitStyle>): HighlightStyle? {
        if (hits.isEmpty()) return null
        if (hits.size == 1) return hits.first().style.normalized()

        val layers = hits.map(::layerOf)
        return when (val state = blend(layers)) {
            is HighlightBlendState.Composite ->
                composeWinner(hits, state.tierKey, state.compositeOpacity)
            is HighlightBlendState.Saturated ->
                composeWinner(hits, state.tierKey, state.compositeOpacity)
            is HighlightBlendState.Rejected ->
                channelFallback(hits)
        }
    }

    /** 图层归一：档位键缺省落最低档；不透明度缺省取颜色 alpha，越界夹到 [0,1]。 */
    private fun layerOf(hit: HitStyle): BlendLayer {
        val tier = hit.tierKey ?: DEFAULT_TIER
        val opacity = (hit.opacity ?: opacityOf(hit.style)).coerceIn(0.0, 1.0)
        return BlendLayer(tier, opacity)
    }

    /**
     * 以生效档层为基底合成样式：基底 fill 按合成不透明度压 alpha；非基底层只不覆盖基底底色，
     * 其文字色 / 粗斜 / 下划线 / 划线 / 包围等通道照并入基底缺省项。
     */
    private fun composeWinner(
        hits: List<HitStyle>,
        tierKey: String,
        composite: Double,
    ): HighlightStyle {
        val winnerIndex = hits.indices.firstOrNull { tierKeyFor(hits[it]) == tierKey } ?: 0
        val factor = composite.coerceIn(0.0, 1.0)
        var merged = hits[winnerIndex].style.normalized().copy(
            fill = scaleColor(hits[winnerIndex].style.fill, factor),
            textColor = scaleColor(hits[winnerIndex].style.textColor, factor),
        )
        hits.forEachIndexed { index, hit ->
            if (index != winnerIndex) {
                // 非基底层只剥离底色（fill）；文字色仅在基底缺省时补入，不覆盖基底已定文字色，
                // 粗斜 / 下划线 / 划线 / 包围等装饰通道照常并入。
                val decoOnly = if (merged.textColor == 0) {
                    hit.style.copy(fill = 0)
                } else {
                    hit.style.copy(fill = 0, textColor = 0)
                }
                merged = HighlightStyle.merge(merged, decoOnly)
            }
        }
        return merged
    }

    /** 计算器拒绝分支：按既有通道口径逐层归并，保留装饰通道，不引入默认色 / 默认档。 */
    private fun channelFallback(hits: List<HitStyle>): HighlightStyle {
        var merged: HighlightStyle? = null
        hits.forEach { merged = HighlightStyle.merge(merged, it.style) }
        return merged!!.normalized()
    }

    private fun tierKeyFor(hit: HitStyle): String = hit.tierKey ?: DEFAULT_TIER

    /**
     * 从样式颜色推不透明度：优先 fill，其次 textColor；无色记 0。
     * 色值带 RGB 但 alpha 字节为 0 时按不透明处理——这是未显式带 alpha 的色值，
     * 不能据此把 RGB 一起压掉。
     */
    internal fun opacityOf(style: HighlightStyle): Double {
        val source = if (style.fill != 0) style.fill else style.textColor
        if (source == 0) return 0.0
        val alpha = (source ushr 24) and 0xFF
        if (alpha == 0) return 1.0
        return alpha / 255.0
    }

    /** 按不透明度因子压颜色 alpha；因子 ≥1 或无色时原样返回，不夹取 RGB。 */
    internal fun scaleColor(color: Int, factor: Double): Int {
        if (color == 0 || factor >= 1.0) return color
        val alpha = (((color ushr 24) and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (color and 0x00FFFFFF)
    }
}
