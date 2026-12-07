package io.legado.app.core.geoevolve.span

/**
 * 沿革区间门面：重叠合并 + 开口闭合后的稳定排序回执；空表 / 倒置段均有显式兜底。
 *
 * 为什么归 core：本件只做纯计算与回执归类，不读时钟、不读网络、不查库表；
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 合并段由 [EvolveMerger] 归并；本门面只负责出回执与稳定排序，不改写归并口径。
 * - 排序稳定：起始年升序 → 末年空值排后 → 地名升序；同输入两次结果逐位一致。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟；预留位供后续回执加盖时间。
 */
object EvolveSpanBoard {

    /**
     * 沿革区间总入口：合并归并后出稳定排列的段清单。
     *
     * @param spans 沿革区间快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；预留位，本件不读系统钟。
     */
    fun board(spans: List<EvolveSpan> = EvolveTable.SAMPLE, nowMs: Long): EvolveOutcome {
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return when (val outcome = EvolveMerger.merge(spans)) {
            is EvolveOutcome.Merged -> EvolveOutcome.Merged(
                spans = outcome.spans.sortedWith(
                    compareBy<MergedSpan> { it.startYear }
                        .thenBy { it.endYear ?: Int.MAX_VALUE }
                        .thenBy { it.labels.firstOrNull().orEmpty() },
                ),
            )
            is EvolveOutcome.Empty -> outcome
            is EvolveOutcome.Invalid -> outcome
        }
    }

    /**
     * 稳定排序入口：原区间按起始年 → 末年（空值排后）→ 地名升序返回新列表。
     *
     * @param spans 沿革区间快照；缺省用内置样本表。
     * @param nowMs 调用方传入时间戳；预留位，本件不读系统钟。
     */
    fun ordered(spans: List<EvolveSpan> = EvolveTable.SAMPLE, nowMs: Long): List<EvolveSpan> {
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return spans.sortedWith(
            compareBy<EvolveSpan> { it.startYear }
                .thenBy { it.endYear ?: Int.MAX_VALUE }
                .thenBy { it.placeName },
        )
    }
}
