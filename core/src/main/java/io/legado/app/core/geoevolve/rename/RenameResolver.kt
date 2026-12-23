package io.legado.app.core.geoevolve.rename

/**
 * 地名沿革解析器：链径装配、一名多地候选排序、查无兜底，纯函数不读系统钟。
 *
 * 为什么排序规则收口在解析层：表册只负责登记链环，展示序（置信度优先、平局今名升序）
 * 由解析层统一给出，避免各调用点自行排序造成口径漂移。
 */
object RenameResolver {

    /**
     * 解析主入口：古名原文 + 链环节快照，出封闭结论。
     *
     * 分支顺序：空名闸 → 精确匹配古名 → 候选装配排序 → 唯一 / 多候选归类；查无原样留痕。
     */
    fun resolve(ancient: String?, links: List<RenameLink>): RenameOutcome {
        val raw = ancient?.trim().orEmpty()
        if (raw.isBlank()) {
            return RenameOutcome.Missed(ancient = raw, trace = "古名为空，未进入沿革映射表。")
        }

        val matched = links.filter { it.ancient == raw }
        if (matched.isEmpty()) {
            return RenameOutcome.Missed(
                ancient = raw,
                trace = "未在沿革映射表命中：$raw，保留原名展示，不凭空补今地。",
            )
        }

        val ranked = matched.map { link ->
            // 链径装配：古名为首环，中间名缺省跳过，今名收尾；保序不丢环。
            val chain = buildList {
                add(link.ancient)
                link.intermediate?.let { add(it) }
                add(link.modern)
            }
            RenameCandidate(
                modern = link.modern,
                confidence = link.confidence,
                chain = chain,
            )
        }.sortedWith(
            compareByDescending<RenameCandidate> { it.confidence.coerceIn(0.0, 1.0) }
                .thenBy { it.modern },
        )

        return if (matched.size == 1) {
            RenameOutcome.Resolved(ancient = raw, ranked = ranked, top = ranked.first())
        } else {
            // 一名多地：候选全量回交上层语境，本层不替考订做选择。
            RenameOutcome.Alternatives(ancient = raw, ranked = ranked)
        }
    }
}
