package io.legado.app.core.geo.place.ancient

import io.legado.app.core.text.order.LabelOrder

/**
 * 古名今地解析器：表册精确匹配 → 候选按置信度降序排序 → 命中 / 查无两态归类。
 *
 * 为什么排序规则收口在解析层：表册只负责登记候选，展示序（置信度优先、平局今名升序）
 * 由解析层统一给出，避免各调用点自行排序造成口径漂移。纯函数，不读系统钟。
 */
object AncientResolver {

    /**
     * 解析主入口：古名原文 + 记录快照，出封闭结论。
     *
     * 分支顺序：空名闸 → 精确匹配表册 → 置信度重排 → 命中回执；查无则原样留痕。
     */
    fun resolve(ancientName: String?, records: List<AncientRecord>): AncientResult {
        val raw = ancientName?.trim().orEmpty()
        if (raw.isBlank()) {
            return AncientResult.Missed(
                ancientName = raw,
                trace = "古名为空，未进入古名今地表。",
            )
        }

        val record = records.firstOrNull { it.ancientName == raw }
            ?: return AncientResult.Missed(
                ancientName = raw,
                trace = "未在古名今地表命中：$raw，保留原样展示，不凭空补今地。",
            )

        // 排序主键：置信度降序；平局按今名升序兜底，保证同置信度时顺序可复现。
        // 置信度先钳到 [0,1]：外部传入越权值不污染排序比较器。
        val ranked = record.candidates.sortedWith(
            compareByDescending<AncientCandidate> { it.confidence.coerceIn(0.0, 1.0) }
                .thenComparator { a, b -> LabelOrder.compare(a.modernName, b.modernName) },
        )
        return AncientResult.Found(record = record, ranked = ranked, top = ranked.first())
    }
}
