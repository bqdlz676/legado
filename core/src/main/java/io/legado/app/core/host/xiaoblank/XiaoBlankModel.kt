package io.legado.app.core.host.xiaoblank

/**
 * 箫声空态兜底模型：六种退化输入各返回确定对象。
 * 口径约束：不允许 null、不允许崩；数值非法时给安全默认值并在 messages 里说明原因。
 */

/** 一条待兜底采样：弦长、张力；线密度在本模块固定为 1.0，只做相对判断。 */
data class BlankSample(
    val length: Double,
    val tension: Double
)

/**
 * 空态结果：scenario 为六种情景之一；ok 表示是否属于可接受的退化态；
 * errorCode 与情景一一对应；baseFreq/ratio 为安全默认或兜底值；
 * safe 恒为 true，表示链路未崩；messages 为非空说明列表。
 */
data class BlankOutcome(
    val scenario: String,
    val ok: Boolean,
    val errorCode: Int,
    val baseFreq: Double,
    val ratio: Double,
    val safe: Boolean,
    val messages: List<String>
)

/**
 * 空态汇总：各情景计数、兜底成功条数、失败条数、采样总数。
 * recovered 指 ok=true 的退化态；failed 指需要上层介入的非法态。
 */
data class BlankStats(
    val scenarioCount: Map<String, Int>,
    val recoveredCount: Int,
    val failedCount: Int,
    val totalSamples: Int
)
