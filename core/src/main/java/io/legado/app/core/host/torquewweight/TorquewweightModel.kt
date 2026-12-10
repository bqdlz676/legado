package io.legado.app.core.host.torquewweight

/**
 * 双权重方案枚举：均衡与省力优先两套口径，可在排序前切换。
 * 权重口径：出力比权重越高越看重省力程度；绳耗权重越高越看重省绳。
 * 两套权重之和恒为 1，保证综合分落在 0 到 1 之间，便于跨方案比较。
 */
enum class WeightScheme(
    val code: String, // 机器可读方案码，便于注记表落库
    val label: String, // 人读方案名，供条目展示
    val outputWeight: Double, // 出力段权重；越大越偏省力
    val ropeWeight: Double // 绳耗段权重；越大越偏省绳
) {
    BALANCED("balanced", "均衡", 0.5, 0.5),
    LABOR_SAVING("labor_saving", "省力优先", 0.7, 0.3);

    /** 权重和校验：恒为 1，防止后续改权重时漏掉归一化 */
    fun weightSum(): Double = outputWeight + ropeWeight
}

/**
 * 井次记录：一次提水作业的原始两项指标。
 * outputRatio 出力比：摇柄半径比卷筒半径折算到 0 到 1，越大越省力；
 * ropeCost 绳耗：本次提水消耗绳长（米），越小越省绳。
 */
data class WellLiftRecord(
    val id: String, // 井次标识，注记条目主键
    val outputRatio: Double, // 出力比，0 到 1
    val ropeCost: Double // 绳耗，米/次，非负
)

/**
 * 排序条目：归一化后的两段指标、综合分、两段贡献占比与名次。
 * 非法记录也返回确定对象：名次取 -1，综合分取 0.0，错误码非 0 表示不可用。
 */
data class RankedItem(
    val record: WellLiftRecord, // 原始井次记录，不做改写
    val normOutput: Double, // 归一化出力分，0 到 1
    val ropeScore: Double, // 归一化省绳分，0 到 1（绳耗越小分越高）
    val outputShare: Double, // 出力段占综合分比例，0 到 1
    val ropeShare: Double, // 绳耗段占综合分比例，0 到 1
    val score: Double, // 综合分，0 到 1
    val schemeCode: String, // 本次排序所用方案码
    val rank: Int, // 名次：1 起；非法条目为 -1
    val errorCode: Int, // 0 成功；4001 非有限；4002 出力比越界；4003 绳耗为负
    val message: String // 人读说明，供注记与排查
) {
    /** 是否为有效排序条目：错误码为 0 才算通过 */
    val isOk: Boolean
        get() = errorCode == 0
}

/**
 * 双权重聚合统计口径：有效与非法计数、综合分极值均值、最优井次与两类单项最优。
 */
data class WeightStats(
    val total: Int, // 传入井次总数
    val validCount: Int, // 有效条目数
    val invalidCount: Int, // 非法条目数
    val minScore: Double, // 有效综合分最小值；无有效条目时为 0.0
    val maxScore: Double, // 有效综合分最大值；无有效条目时为 0.0
    val averageScore: Double, // 有效综合分均值；无有效条目时为 0.0
    val topId: String, // 综合分最高井次标识；无有效条目时为空串
    val bestOutputId: String, // 出力比最高井次标识；无有效条目时为空串
    val lowestRopeId: String, // 绳耗最低井次标识；无有效条目时为空串
    val invalidRatio: Double, // 非法条目占总条目比例，0 到 1
    val schemeCode: String // 本次统计所用方案码
)
