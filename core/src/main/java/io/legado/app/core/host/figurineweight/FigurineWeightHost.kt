package io.legado.app.core.host.figurineweight

/**
 * 双权重排序主管：校验条目 → 工时归一化 → 加权打分 → 名次与贡献分解。
 * 口径：非法条目移出名次表并计数，不抛异常；归一化与占比处先判零，杜绝除零。
 */
class FigurineWeightHost {

    /**
     * 排序入口：先把非法条目剔出名次表并单独计数，合法条目归一后加权排序，再截 TopK；
     * 脏数据不污染名次但不被静默丢弃，空合法集也返回确定空榜而不抛异常。
     * @param items 待排俑品列表
     * @param scheme 权重方案，均衡或成品优先可切
     * @param topK 需要截取的前列条数；小于等于 0 表示不取前列
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): WeightRanking {
        // 分离合法与非法：指标非有限、成品率越界、工时为负的条目不计入名次，
        // 单独统计非法条数，保证脏数据不污染排序但不被静默丢弃。
        val valid = ArrayList<WeightItem>()
        var invalidCount = 0
        for (item in items) {
            if (isValid(item)) {
                valid.add(item)
            } else {
                invalidCount += 1
            }
        }
        if (valid.isEmpty()) {
            // 空合法集：返回空名次表与空 TopK，字段全部确定，不构造伪记录。
            return WeightRanking(scheme, emptyList(), emptyList(), 0, invalidCount)
        }

        // 工时归一化基准：取合法条目中的最大工时；最大工时为零说明全部零工时，
        // 此时工时效率统一回落 0，避免除以零。
        val maxHours = valid.maxOf { it.laborHours }
        val records = valid.map { item ->
            val hoursEfficiency = if (maxHours > WeightBounds.HOURS_MIN) {
                1.0 - item.laborHours / maxHours
            } else {
                0.0
            }
            // 两段贡献按方案权重展开：成品段为权重乘成品率，工时段为权重乘工时效率。
            val yieldContrib = scheme.yieldWeight * item.yieldRate
            val hourContrib = scheme.hourWeight * hoursEfficiency
            val score = yieldContrib + hourContrib
            // 占比以总分作分母；总分零（理论上成品率工时效率皆零）时占比回落 0。
            val yieldShare = if (score > 0.0) yieldContrib / score else 0.0
            val hourShare = if (score > 0.0) hourContrib / score else 0.0
            WeightRecord(
                rank = 0,
                id = item.id,
                name = item.name,
                score = score,
                yieldContrib = yieldContrib,
                hourContrib = hourContrib,
                yieldShare = yieldShare,
                hourShare = hourShare
            )
        }

        // 名次排序：总分降序；同分时按 id 升序兜底，保证同批结果稳定可复现。
        val sorted = records.sortedWith(
            compareByDescending<WeightRecord> { it.score }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, record ->
            record.copy(rank = index + 1)
        }

        // TopK 截取：K 非法或越界时收敛为空或全表，不抛越界异常。
        val safeK = if (topK < 0) 0 else topK
        val topRecords = if (safeK == 0) emptyList() else ranked.take(safeK)
        return WeightRanking(
            scheme = scheme,
            records = ranked,
            topK = topRecords,
            validCount = ranked.size,
            invalidCount = invalidCount
        )
    }

    /** 条目合法性：三项指标都须有限且落在区间内；id 空串不阻断排序，仅作展示。 */
    private fun isValid(item: WeightItem): Boolean {
        if (!item.yieldRate.isFinite() || !item.laborHours.isFinite()) {
            return false
        }
        if (item.yieldRate < WeightBounds.YIELD_MIN || item.yieldRate > WeightBounds.YIELD_MAX) {
            return false
        }
        return item.laborHours >= WeightBounds.HOURS_MIN
    }

    /** 工时效率：工时越低效率越高；最大工时为零时统一回落 0，杜绝除零。 */
    private fun efficiencyOf(hours: Double, maxHours: Double): Double {
        if (maxHours <= WeightBounds.HOURS_MIN) {
            return 0.0
        }
        return 1.0 - hours / maxHours
    }

    /** 名次取回：按名次序号取记录；越界回落空值，由调用方按空态处理。 */
    fun recordAt(ranking: WeightRanking, rank: Int): WeightRecord? {
        return ranking.records.firstOrNull { it.rank == rank }
    }

    /** 记录拆解文案：两段贡献与占比拼成备注，供注记展示，不参与排序口径。 */
    fun breakdownText(record: WeightRecord): String {
        val yieldPart = "成品段${format2(record.yieldContrib)}（${percent(record.yieldShare)}）"
        val hourPart = "工时段${format2(record.hourContrib)}（${percent(record.hourShare)}）"
        return "$yieldPart｜$hourPart"
    }

    /** 方案中文名：供报表列名与方案对照备注使用。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 方案说明清单：标签与适用说明成对返回，供选型备注逐项展示。 */
    fun schemeDescriptions(): List<Pair<String, String>> {
        return WeightScheme.values().map { it.label to it.description }
    }

    /** 两位小数格式化：仅用于文案，非法值回落 0.00。 */
    private fun format2(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        return String.format("%.2f", safe)
    }

    /** 百分比格式化：占比乘一百后保留一位小数。 */
    private fun percent(share: Double): String {
        val safe = if (share.isFinite()) share else 0.0
        return String.format("%.1f", safe * 100.0) + "%"
    }
}
