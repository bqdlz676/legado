package io.legado.app.core.host.sourcehealth

/**
 * 书源健康度模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明全部类型）。
 *
 * 打分口径：成功 / 失败次数折算成功率基数，再按最近失败时刻做新鲜度衰减，
 * 最终得 0..100 整数分并映射等级。时间一律由事件入参 nowMs 提供，不取系统钟。
 */

/**
 * 健康度原始记录。
 *
 * @property id 书源唯一标识；空白串记为非法条目，剔除并计入 invalid。
 * @property success 累计成功次数；负数记非法。
 * @property failure 累计失败次数；负数记非法。
 * @property lastFailAt 最近一次失败时刻毫秒戳；晚于 nowMs 按当前时刻钳制。
 */
data class HealthRecord(
    val id: String,
    val success: Int,
    val failure: Int,
    val lastFailAt: Long,
)

/** 健康等级：优 / 良 / 中 / 弱 / 失效。 */
enum class HealthGrade {

    Excellent,
    Good,
    Fair,
    Poor,
    Broken,
}

/**
 * 健康度结果条目。
 *
 * @property rank 名次，从 1 开始，按分数降序
 * @property id 书源标识
 * @property score 0..100 整数分
 * @property grade 映射等级
 * @property successShare 成功率基数 0..100
 * @property penalty 新鲜度扣减 0..30
 */
data class RankedHealth(
    val rank: Int,
    val id: String,
    val score: Int,
    val grade: HealthGrade,
    val successShare: Int,
    val penalty: Int,
)

/** 健康度结果显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface HealthHostState {

    /** 记录全部合法。 */
    data class Ready(
        val ordered: List<RankedHealth>,
        val invalid: Int,
    ) : HealthHostState

    /** 存在非法条目；可评分部分照常给出名次。 */
    data class Degraded(
        val ordered: List<RankedHealth>,
        val invalid: Int,
    ) : HealthHostState

    /** 过滤后无有效记录，数据链路正常。 */
    data class Empty(
        val ordered: List<RankedHealth>,
        val invalid: Int,
    ) : HealthHostState

    /** 数据缺失：携带可读原因，终端态驳回后续事件。 */
    data class Failed(
        val reason: String,
    ) : HealthHostState
}

/** 回执标记：OK 全合规；INVALID 终端态驳回。 */
enum class HealthMark {

    OK,
    INVALID,
}

/** 健康度状态机输入事件封闭集合。 */
sealed interface HealthEvent {

    /** 数据就绪：替换内部全量记录，nowMs 为当前参考时刻。 */
    data class DataReady(
        val records: List<HealthRecord>,
        val nowMs: Long,
    ) : HealthEvent

    /** 数据缺失：进入 Failed 态。 */
    data class DataMissing(
        val reason: String,
    ) : HealthEvent

    /** 用新记录重算，nowMs 为当前参考时刻。 */
    data class Refresh(
        val records: List<HealthRecord>,
        val nowMs: Long,
    ) : HealthEvent

    /** 复位：记录清空。 */
    data object Reset : HealthEvent
}
