package io.legado.app.core.host.midnightweight

/** 段标签，本包内自包含定义，避免跨包耦合。 */
enum class WeightSegment { NIGHT, DAWN_TWILIGHT, DAY, DUSK_TWILIGHT }

/** 两套可切换权重方案：时长优先 / 光强优先。 */
enum class WeightScheme { DURATION_FIRST, LIGHT_FIRST }

/**
 * 方案元数据：记录双权重系数与展示标签。
 * 系数集中在 Host 查表，切换方案时只改查表结果，不散落到排序逻辑里。
 */
data class WeightSchemeMeta(
    val scheme: WeightScheme,
    val durationCoef: Double,
    val intensityCoef: Double,
    val label: String
)

/**
 * 一个光段时间窗：起止分钟、归一化光强 0..1。
 * 时长由起止分钟差推算，Host 对负值与越界光强做兜底钳制。
 */
data class SegmentWindow(
    val segment: WeightSegment,
    val startMinute: Int,
    val endMinute: Int,
    val lightIntensity: Double
)

/**
 * 单段贡献分解：原始得分与占总得分百分比。
 * sharePercent 为 0..100 的百分数；总得分零时各段占比记 0。
 */
data class SegmentContribution(
    val segment: WeightSegment,
    val durationMinutes: Int,
    val lightIntensity: Double,
    val scheme: WeightScheme,
    val rawScore: Double,
    val sharePercent: Double
)

/**
 * 带名次的排序条目；rank 从 1 起，等值按枚举序排名，结果确定。
 */
data class WeightRankEntry(val contribution: SegmentContribution, val rank: Int)

/**
 * 排序结果：TopK 列表、全量贡献分解与带名次条目。
 * totalScore 为全段得分之和；空窗时为 0.0，列表为空不抛异常。
 */
data class WeightRanking(
    val scheme: WeightScheme,
    val totalScore: Double,
    val topK: List<SegmentContribution>,
    val contributions: List<SegmentContribution>,
    val entries: List<WeightRankEntry>
)
