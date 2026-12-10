package io.legado.app.core.host.curdlewweight

/**
 * curdlewweight —— 双权重排序模型。
 * 口径：批次按“出豆腐率”与“耗柴”双权重打分排序，输出 TopK 与逐条贡献分解；
 * 两套权重方案（均衡 / 出成优先）可切换，归一化在批内完成。
 */

/** 权重方案：出成权重与耗柴权重成对出现，二者之和为 1。 */
enum class CurdlewScheme(
    /** 出豆腐率权重：越高越看重出成。 */
    val yieldWeight: Double,
    /** 耗柴权重：越低越省柴，归一化后按“越省越优”计分。 */
    val fuelWeight: Double,
) {
    /** 均衡方案：出成与耗柴各占一半。 */
    BALANCED(0.5, 0.5),

    /** 出成优先方案：七成看出成，三成看省柴，适合抢出成的批次。 */
    YIELD_FIRST(0.7, 0.3),
}

/**
 * 批次记录：批次号、出豆腐率（公斤豆腐/公斤干豆，越高越好）、耗柴（公斤柴/批，越低越好）。
 * 适用条件：两条指标都在同一批口径下录入；跨口径比较由上层先折算。
 */
data class CurdlewRecord(
    val batchId: String,
    val yieldRate: Double,
    val fuelKg: Double,
)

/**
 * 逐条贡献分解：出成段得分、耗柴段得分，以及两段在总分里的占比（0~1）。
 * 为什么单独存占比：排序只看总分不够复盘，要能说清每条名次是出成拉的还是省柴拉的。
 */
data class CurdlewContribution(
    val yieldPart: Double,
    val fuelPart: Double,
    val yieldShare: Double,
    val fuelShare: Double,
)

/** 排序结果条目：原记录、总分、名次（1 起）、贡献分解。 */
data class CurdlewRanked(
    val record: CurdlewRecord,
    val score: Double,
    val rank: Int,
    val contribution: CurdlewContribution,
)

/**
 * 排序出参：上榜条目（已按分数降序）、被剔除的非法批次号。
 * 非法指指标为 NaN、批次号为空；剔除后不参与归一化，避免污染整批分数。
 */
data class CurdlewOutcome(
    val ranked: List<CurdlewRanked>,
    val invalidIds: List<String>,
) {
    /** 上榜条数：供 TopK 与统计层核对。 */
    val validCount: Int get() = ranked.size

    /** 取第 k 名（1 起）；越界返回 null，由调用侧判空。 */
    fun at(rank: Int): CurdlewRanked? = ranked.firstOrNull { it.rank == rank }
}

/** 归一化兜底常数：指标批内全相同时，分母为零，统一给中性分 0.5。 */
object CurdlewNorm {
    /** 中性分：既不偏优也不偏劣，等价于排在批内中位。 */
    const val NEUTRAL = 0.5
}

/** 分数档位：加权总分压到 [0,1] 后按三档归级，供排产分级处理。 */
object CurdlewBand {
    /** 优：出成与省柴综合靠前，优先排产。 */
    const val A = 1

    /** 良：综合中等，正常排产。 */
    const val B = 2

    /** 差：综合靠后，需复盘工艺或燃料。 */
    const val C = 3

    /** 优档分数线：总分 ≥ 此值归优。 */
    const val A_MIN = 0.7

    /** 良档分数线：总分 ≥ 此值归良，低于此值归差。 */
    const val B_MIN = 0.4
}

/** 档位结果：编号、中文名、落档理由，理由写清分数线依据便于复核。 */
data class CurdlewBandResult(
    val bandCode: Int,
    val bandName: String,
    val reason: String,
)

/** 非法条目：批次号 + 剔除原因，供排障清单逐条核对坏在哪一项。 */
data class CurdlewInvalidEntry(
    val batchId: String,
    val reason: String,
)

/** 档位编号到中文名对照：宿主与统计共用，避免两处文案漂移。 */
object CurdlewBandName {
    /** 按编号取档位名；未知编号兜底为“未定档”，不返回 null。 */
    fun of(code: Int): String = when (code) {
        CurdlewBand.A -> "优"
        CurdlewBand.B -> "良"
        CurdlewBand.C -> "差"
        else -> "未定档"
    }
}
