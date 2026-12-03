package io.legado.app.core.text.match

/**
 * 命中区间合并与抑制（纯函数，不改入参）。
 *
 * 为什么单独成件：一趟原始扫描可能吐出互相重叠的多条命中（「中国人」压住「中国」），
 * 高亮与卡片不能重叠落两层。裁决口径与 [TermIndex.scanLongestFirst] 一致：同一 span 冲突
 * 时最长优先；等长再按 kind 优先序（典故 > 人物 > 地名 > 名物 > 度量）；仍平手按 termId
 * 字典序定先后，保证同输入两次裁决结果逐字段一致。被压下的命中进 [MergeResult.suppressed]
 * 供调试回看，不丢弃上下文。
 */
object HitMerger {

    /**
     * 一条带类别与原文回显的命中；[start] 含 / [end] 不含，下标对齐扫描原文。
     * 由 [TermIndex] 装配，合并器只认区间、kind 与 id，不关心来源。
     */
    data class TermHit(
        val start: Int,
        val end: Int,
        val termId: String,
        val term: String,
        val kind: TermDictionary.TermKind,
    ) {
        /** 命中跨度（UTF-16 code unit 数）。 */
        val length: Int get() = end - start
    }

    /** 合并结果：[winners] 互不重叠，[suppressed] 是被裁决压下的原始命中。 */
    data class MergeResult(
        val winners: List<TermHit>,
        val suppressed: List<TermHit>,
    )

    /**
     * 裁决入口：输入列表原样保留，排序在副本上做。空列表直接给双空，不抛。
     * 贪心选取：按优先级序逐条入列，与已入列胜者重叠的后来者进抑制清单。
     */
    fun resolve(hits: List<TermHit>): MergeResult {
        if (hits.isEmpty()) return MergeResult(emptyList(), emptyList())

        val ordered = hits.sortedWith(
            compareBy(
                { it.start },
                { -it.length },
                { it.kind.priority },
                { it.termId },
            ),
        )
        val winners = mutableListOf<TermHit>()
        val suppressed = mutableListOf<TermHit>()

        for (hit in ordered) {
            val clash = winners.firstOrNull { overlaps(it, hit) }
            if (clash == null) {
                winners.add(hit)
            } else {
                suppressed.add(hit)
            }
        }
        return MergeResult(winners.toList(), suppressed.toList())
    }

    /** 半开区间相交判定：端点相接（end == start）不算重叠。 */
    private fun overlaps(a: TermHit, b: TermHit): Boolean =
        a.start < b.end && b.start < a.end
}
