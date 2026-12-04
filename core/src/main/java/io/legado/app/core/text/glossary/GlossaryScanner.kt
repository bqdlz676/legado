package io.legado.app.core.text.glossary

import io.legado.app.core.text.match.HitMerger

/**
 * 对外扫描口：在已装配的 [GlossaryCatalog.GlossaryBundle] 上跑最长优先裁决，输出互不重叠的
 * 词条命中。
 *
 * 为什么薄：裁决与预算都在 match 引擎内（`scanLongestFirst` + HitMerger + 双闸预算），
 * 本件只做引擎命中 → 对外 [GlossaryHit] 的类型回映，不另排优先级、不二次去重。预算超限
 * 时引擎打截断标记，扫描不断流、不补造命中；标记由 [ScanResult.truncated] 带回。
 */
class GlossaryScanner(private val bundle: GlossaryCatalog.GlossaryBundle) {

    /** 一条对外命中：[start] 含 / [end] 不含，下标对齐扫描原文；[matchedTerm] 保留台账原写法。 */
    data class GlossaryHit(
        val start: Int,
        val end: Int,
        val kind: GlossaryKind,
        val termId: String,
        val matchedTerm: String,
    )

    /** 一趟扫描结果：[hits] 互不重叠；[truncated] 为预算是否触发截断。 */
    data class ScanResult(
        val hits: List<GlossaryHit>,
        val truncated: Boolean,
    )

    /** 完整结果：命中清单 + 预算截断标记。 */
    fun scan(text: CharSequence): ScanResult {
        val outcome = bundle.index.mergeOutcome(text)
        val hits = outcome.hits.map { it.toGlossaryHit() }
        return ScanResult(hits = hits, truncated = outcome.truncated)
    }

    /** 便捷口：只要命中清单；截断标记见 [scan]。 */
    fun highlight(text: CharSequence): List<GlossaryHit> = scan(text).hits

    private fun HitMerger.TermHit.toGlossaryHit(): GlossaryHit = GlossaryHit(
        start = start,
        end = end,
        kind = GlossaryKind.fromTermKind(kind),
        termId = termId,
        matchedTerm = term,
    )
}
