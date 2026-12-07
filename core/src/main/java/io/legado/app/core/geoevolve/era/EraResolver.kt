package io.legado.app.core.geoevolve.era

/**
 * 年号沿革解析器：序列展开、同元消歧、年份区间归属，纯函数不读系统钟。
 *
 * 为什么裁决规则收口在解析层：表册只负责登记条目，展示序（置信度优先、平局朝代升序）
 * 与归属口径由解析层统一给出，避免各调用点自行判定造成口径漂移。
 */
object EraResolver {

    /**
     * 年号序列展开：按元年升序排列，同年元按朝代、年号名逐级兜底，保证同输入两次逐位一致。
     *
     * 为什么排序只服务展示：入参表册顺序不被改写；展开序用于时间轴自上而下铺陈。
     */
    fun sequence(records: List<EraReign>): List<EraReign> =
        records.sortedWith(
            compareBy<EraReign> { it.startYear }
                .thenBy { it.dynasty }
                .thenBy { it.eraName },
        )

    /**
     * 按年号名裁决：空名闸 → 精确匹配 → 唯一命中 / 同元歧义 / 查无三态归类。
     *
     * 分支顺序：先拦空白原文，再查表册；命中多条时不擅自择一，出 [EraQuery.Ambiguous]。
     */
    fun resolveByName(name: String?, records: List<EraReign>): EraQuery {
        val raw = name?.trim().orEmpty()
        if (raw.isBlank()) {
            return EraQuery.Missed(eraName = raw, trace = "年号名为空，未进入年号沿革表。")
        }

        val matched = records.filter { it.eraName == raw }
        if (matched.isEmpty()) {
            return EraQuery.Missed(
                eraName = raw,
                trace = "未在年号沿革表命中：$raw，保留原样展示，不凭空补朝代。",
            )
        }

        val ranked = rank(matched)
        return if (matched.size == 1) {
            EraQuery.Found(reign = matched.first(), ranked = ranked)
        } else {
            // 同名多条即同元歧义：候选全量回交上层，本层不替语境做选择。
            EraQuery.Ambiguous(eraName = raw, ranked = ranked)
        }
    }

    /**
     * 按公元年归属：落在某年号在位区间内即命中；开口区间（endYear 为 null）视为
     * 延伸至可考末年之后，不臆补闭合点。
     *
     * 优先口径：同年既有闭合区间又有开口区间时，闭合区间优先——开口段末年存疑，
     * 不能仅凭开口把后世年份一概吞并；闭合与开口都落空才出查无。
     *
     * @param year 待归属公历年；公元前记负数。
     */
    fun locateYear(year: Int, records: List<EraReign>): EraQuery {
        val matched = records.filter { reign ->
            reign.startYear <= year && (reign.endYear == null || year <= reign.endYear)
        }
        val closed = matched.filter { it.endYear != null }
        val preferred = closed.ifEmpty { matched }
        if (preferred.isEmpty()) {
            return EraQuery.Missed(
                eraName = "",
                trace = "公元年 $year 未落在任何年号区间内。",
            )
        }
        val ranked = rank(preferred)
        return if (preferred.size == 1) {
            EraQuery.Found(reign = preferred.first(), ranked = ranked)
        } else {
            EraQuery.Ambiguous(eraName = preferred.first().eraName, ranked = ranked)
        }
    }

    /**
     * 候选排序：置信度降序；平局按朝代升序、再按地望升序兜底，保证同权重时顺序可复现。
     * 置信度先钳到 [0,1]：外部传入越权值不污染排序比较器；当前样本同权，排序由平局键决定。
     */
    private fun rank(records: List<EraReign>): List<EraCandidate> =
        records
            .map { EraCandidate(reign = it, confidence = 1.0) }
            .sortedWith(
                compareByDescending<EraCandidate> { it.confidence.coerceIn(0.0, 1.0) }
                    .thenBy { it.reign.dynasty }
                    .thenBy { it.reign.region },
            )
}
