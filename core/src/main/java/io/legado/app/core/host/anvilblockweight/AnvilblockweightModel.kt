package io.legado.app.core.host.anvilblockweight

/**
 * 两套工位权重方案：熔量侧与锤次侧的配比。
 * 为什么权重和恒为 1：两侧都是归一化后的份额，和为 1 才能让总分落在可比区间，方案切换时不漂移量程。
 */
enum class WeightScheme(
    /** 熔量侧权重：占总分的份额。 */
    val meltWeight: Double,

    /** 锤次侧权重：占总分的份额。 */
    val hammerWeight: Double
) {
    /** 均衡方案：熔量与锤次各占一半，适合两类因素都要看的排产。 */
    BALANCED(0.5, 0.5),

    /** 熔量偏重方案：熔量占七成、锤次占三成，适合先按熔炼产能排工位。 */
    MELT_HEAVY(0.7, 0.3)
}

/**
 * 条目级与批次级错误码：坏参分档返回，Host 不抛异常。
 */
enum class WeightErrorCode {
    /** 批次合法，排序成立。 */
    OK,

    /** 批次为空：没有可排工位，返回空列表的确定回执。 */
    EMPTY_BATCH,

    /** 熔量为 NaN：无法参与归一化，整条记非法。 */
    MELT_NAN,

    /** 熔量为负：熔量不存在负值，整条记非法。 */
    MELT_NEGATIVE,

    /** 锤次为负：锤次计数不存在负值，整条记非法。 */
    HAMMER_NEGATIVE,

    /** 工位标识为空白：无法区分条目，整条记非法。 */
    BLANK_ID,

    /** 重复标识：同 id 只留首次出现，后续条目记重复非法。 */
    DUPLICATE_ID
}

/**
 * 工位输入：工位标识、本批熔量、累计锤次。
 * 为什么锤次用 Int：锤次是可数次数，连续小数没有物理意义。
 */
data class StationInput(
    /** 工位标识：非空字符串，去重以此为准。 */
    val stationId: String,

    /** 本批熔量，单位千克；合法区间 [0, +∞)。 */
    val meltKg: Double,

    /** 累计锤次，单位次；合法区间 [0, +∞)。 */
    val hammerCount: Int
)

/**
 * 单工位得分回执：总分与两侧贡献分开记，便于分解“凭什么排到这个名次”。
 */
data class StationScore(
    /** 工位标识。 */
    val stationId: String,

    /** 总分 = 熔量段 + 锤次段，归一化后落在 [0, 1] 附近。 */
    val totalScore: Double,

    /** 熔量段贡献：熔量权重 × 熔量归一化份额。 */
    val meltSegment: Double,

    /** 锤次段贡献：锤次权重 × 锤次归一化份额。 */
    val hammerSegment: Double,

    /** 名次：从 1 起；非法条目名次为 0，不占正式名次。 */
    val rank: Int,

    /** 条目错误码：OK 表示进入正式排序。 */
    val errorCode: WeightErrorCode
)

/**
 * 整批排序回执：TopK 与全量分列，方案、取数上限、合法非法计数随回执带回。
 * 列表不可变：排序完成后不再改动，上层只读。
 */
data class WeightRankResult(
    /** 取名次段：只含合法条目，长度不超过 k 与合法条数的较小值。 */
    val topK: List<StationScore>,

    /** 全量回执：合法与非法条目都在，非法条目名次为 0。 */
    val all: List<StationScore>,

    /** 本批采用的权重方案。 */
    val scheme: WeightScheme,

    /** 请求的取数上限；实际 TopK 已钳到合法条数以内。 */
    val requestedK: Int,

    /** 合法条目条数：进入正式排序的工位数。 */
    val validCount: Int,

    /** 非法条目条数：坏参与重复标识合计。 */
    val invalidCount: Int,

    /** 批次错误码：OK 表示批次非空且至少有一条合法。 */
    val errorCode: WeightErrorCode,

    /** 中文提示：排序结论或回退原因。 */
    val message: String
)

/**
 * 贡献主导侧：看一条工位得分主要由熔量还是锤次撑起。
 * 为什么单列枚举：上层排产时可按主导侧分流——熔量主导走熔炼优先，锤次主导走锻打优先。
 */
enum class DominantSide(val label: String) {
    /** 熔量段明显高于锤次段：熔量主导。 */
    MELT("熔量主导"),

    /** 锤次段明显高于熔量段：锤次主导。 */
    HAMMER("锤次主导"),

    /** 两侧基本持平：不偏科，均衡排产。 */
    BALANCED_TIE("两侧持平")
}

/**
 * 批次得分区间：最高分、最低分与分差。
 * 分差小说明工位产能接近，排产弹性大；分差大说明头尾分化明显。
 */
data class ScoreRange(
    val topScore: Double,
    val bottomScore: Double,
    val spread: Double
)
