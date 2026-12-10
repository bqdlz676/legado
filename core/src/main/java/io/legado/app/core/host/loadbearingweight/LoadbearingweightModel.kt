package io.legado.app.core.host.loadbearingweight

/**
 * 双权重排序注记：按承重比与耗篾两套工艺量给篓次打分排序。
 * 承重比越高越好；耗篾越低越好，故耗篾先在批次内 min-max 反向归一化。
 * 两套权重方案可切：均衡 / 省篾优先。非法条目带错误码落表，不进排序。
 */

/** 权重方案：承重权重 + 耗篾权重，两者之和恒为 1，保证综合分落在 0..1。 */
enum class WeightScheme(
    val code: Int,
    val label: String,
    val weightLoad: Double,
    val weightStrip: Double
) {
    // 均衡：承重与省篾各占一半，用于常规选型
    BALANCED(0, "均衡", 0.5, 0.5),
    // 省篾优先：耗篾权重压到 0.65，承重让到 0.35，用料紧张时选用
    STRIP_SAVING(1, "省篾优先", 0.35, 0.65)
}

/** 错误码表：0 成功，其余对应一类非法条目。 */
object WeightErrorCode {
    const val OK = 0
    const val ERR_NAN = 1
    const val ERR_NEG_LOAD = 2
    const val ERR_NEG_CONSUMPTION = 3
    const val ERR_EMPTY_ID = 4
}

/** 待排条目：承重比 0..1，耗篾为非负工艺量，id 用于回查篓样。 */
data class WeightItem(
    val id: String,
    val loadRatio: Double,
    val consumption: Double
)

/** 排序条目：含双段得分、综合分与贡献分解；非法条目 rank 置 -1。 */
data class RankEntry(
    val id: String,
    val loadRatio: Double,
    val consumption: Double,
    val loadScore: Double,
    val stripScore: Double,
    val score: Double,
    // 承重段占综合分比例：0..1，与耗篾段占比之和为 1
    val loadShare: Double,
    // 耗篾段占综合分比例
    val stripShare: Double,
    val rank: Int,
    // 并列兜底键：综合分相同时按 id 字典序破并列，此处回显该键
    val tieKey: String,
    val errorCode: Int,
    val errorMessage: String?
)

/** 排序结果：全量条目（含非法）与 TopK 切片；方案信息随结果回显。 */
data class RankingResult(
    val schemeCode: Int,
    // 有效条目条数：进过打分排序的条目数
    val validCount: Int,
    // 非法条目条数：校验未过、未进排序的条目数
    val invalidCount: Int,
    val schemeLabel: String,
    val entries: List<RankEntry>,
    val topK: List<RankEntry>
)

/** 打分与归一化核心：纯函数，批次内归一化，跨批次不共享极值。 */
object WeightRankCalc {

    private fun messageOf(code: Int): String? = when (code) {
        WeightErrorCode.OK -> null
        WeightErrorCode.ERR_NAN -> "承重比或耗篾为 NaN / 无穷大"
        WeightErrorCode.ERR_NEG_LOAD -> "承重比不能为负"
        WeightErrorCode.ERR_NEG_CONSUMPTION -> "耗篾不能为负"
        WeightErrorCode.ERR_EMPTY_ID -> "条目标识为空"
        else -> "未知错误"
    }

    // 单条校验：先数值域，再正负，最后空标识；顺序保证 NaN 不混进比较运算
    private fun validate(item: WeightItem): Int {
        if (!item.loadRatio.isFinite() || !item.consumption.isFinite()) {
            return WeightErrorCode.ERR_NAN
        }
        if (item.loadRatio < 0.0) return WeightErrorCode.ERR_NEG_LOAD
        if (item.consumption < 0.0) return WeightErrorCode.ERR_NEG_CONSUMPTION
        if (item.id.isBlank()) return WeightErrorCode.ERR_EMPTY_ID
        return WeightErrorCode.OK
    }

    /** 整批打分：先剔非法，再在有效集内做耗篾归一化，最后按方案加权排序。 */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): RankingResult {
        // 校验逐条过：非法条目原样转成错误 RankEntry，保留在全量列表末尾语义位
        val validated = items.map { item ->
            val code = validate(item)
            if (code != WeightErrorCode.OK) {
                RankEntry(
                    id = item.id,
                    loadRatio = item.loadRatio,
                    consumption = item.consumption,
                    loadScore = 0.0,
                    stripScore = 0.0,
                    score = 0.0,
                    loadShare = 0.0,
                    stripShare = 0.0,
                    rank = -1,
                    tieKey = "",
                    errorCode = code,
                    errorMessage = messageOf(code)
                )
            } else {
                null
            }
        }
        val invalid = validated.filterNotNull()
        val validItems = items.filter { validate(it) == WeightErrorCode.OK }
        // 耗篾极值：min-max 归一化需要批次内最大最小；全同值时退化为满分
        val minConsumption = validItems.minByOrNull { it.consumption }?.consumption ?: 0.0
        val maxConsumption = validItems.maxByOrNull { it.consumption }?.consumption ?: 0.0
        val range = maxConsumption - minConsumption
        // 逐条算双段得分与综合分；承重比本身已在 0..1，直接作承重段得分
        val scored = validItems.map { item ->
            val loadScore = item.loadRatio
            // 耗篾反向归一化：耗篾越低 stripScore 越高；range 为 0 时全部给满分，避免除零
            val stripScore = if (range <= 0.0) {
                1.0
            } else {
                (maxConsumption - item.consumption) / range
            }
            val score = scheme.weightLoad * loadScore + scheme.weightStrip * stripScore
            // 贡献分解：综合分为 0 时两段各摊一半，避免零分母；否则按段贡献占比
            val loadShare: Double
            val stripShare: Double
            if (score <= 0.0) {
                loadShare = 0.5
                stripShare = 0.5
            } else {
                loadShare = scheme.weightLoad * loadScore / score
                stripShare = scheme.weightStrip * stripScore / score
            }
            RankEntry(
                id = item.id,
                loadRatio = item.loadRatio,
                consumption = item.consumption,
                loadScore = loadScore,
                stripScore = stripScore,
                score = score,
                loadShare = loadShare,
                stripShare = stripShare,
                rank = 0,
                tieKey = item.id,
                errorCode = WeightErrorCode.OK,
                errorMessage = null
            )
        }
        // 排序：综合分降序；并列时按 id 字典序兜底，保证结果确定性
        val ordered = scored.sortedWith(
            compareByDescending<RankEntry> { it.score }.thenBy { it.id }
        )
        // 名次落位：从 1 起编，并列不跳号，按排序位次给名
        val ranked = ordered.mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }
        // TopK：K 非正取空；超过有效条数时截到有效条数，不补非法条目
        val k = when {
            topK <= 0 -> 0
            topK > ranked.size -> ranked.size
            else -> topK
        }
        val top = ranked.take(k)
        // 全量列表 = 有效排名条目 + 非法条目，非法条目排在后段便于对账
        val all = ranked + invalid
        return RankingResult(
            schemeCode = scheme.code,
            validCount = ranked.size,
            invalidCount = invalid.size,
            schemeLabel = scheme.label,
            entries = all,
            topK = top
        )
    }
}

/** 条目健康度与方案说明：排序之外的辅助诊断，不改变排序口径。 */
object WeightDiagnostics {

    /** 承重偏弱下限：loadRatio 低于此值记偏弱。 */
    private const val LOAD_RATIO_WEAK_MIN: Double = 0.4

    /** 用料偏高上限：consumption 高于此值记用料偏高。 */
    private const val CONSUMPTION_HIGH_MAX: Double = 8.0

    // 严重度：-1 非法，0 健康，1 承重偏弱，2 用料偏高；阈值为工艺经验分界
    fun severityOf(item: WeightItem): Int {
        if (!item.loadRatio.isFinite() || !item.consumption.isFinite()) return -1
        if (item.loadRatio < 0.0 || item.consumption < 0.0 || item.id.isBlank()) return -1
        if (item.loadRatio < LOAD_RATIO_WEAK_MIN) return 1
        if (item.consumption > CONSUMPTION_HIGH_MAX) return 2
        return 0
    }

    // 方案一句话说明：把双权重数值翻成中文，供界面落字与批次对账
    fun describeScheme(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "承重与省篾各半，常规选型用"
        WeightScheme.STRIP_SAVING -> "省篾权重更高，用料紧张时用"
    }

    // 健康度标签：与严重度一一对应，避免界面直接暴露数字码
    fun labelOfSeverity(severity: Int): String = when (severity) {
        -1 -> "非法"
        0 -> "健康"
        1 -> "承重偏弱"
        2 -> "用料偏高"
        else -> "未知"
    }
}
