package io.legado.app.core.host.numbatch

/**
 * 编号分批模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：起始号、总数、每批容量换算成批数、末批个数与补齐缺口；总数为空按空态，
 * 每批容量或起始号非法按 Failed，不臆造批次。
 */

/**
 * 分批只读快照。
 *
 * @property startNumber 入参原始起始号。
 * @property totalCount 入参原始总数。
 * @property batchSize 入参原始每批容量。
 * @property batches 批数，向上取整。
 * @property lastBatchCount 末批实际个数。
 * @property needFill 末批是否未满、需补齐到每批容量。
 * @property fillCount 末批补齐缺口个数。
 * @property endNumber 末号（起始号 + 总数 - 1）。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class BatchState(
    val startNumber: Int,
    val totalCount: Int,
    val batchSize: Int,
    val batches: Int,
    val lastBatchCount: Int,
    val needFill: Boolean,
    val fillCount: Int,
    val endNumber: Int,
    val reason: String,
)

/** 处置标记：OK 整批齐整；SHORT 末批未满；EMPTY 总数为空；INVALID 容量或起始号非法。 */
enum class BatchMark {

    OK,
    SHORT,
    EMPTY,
    INVALID,
}

/**
 * 分批状态机输入事件封闭集合。
 *
 * 视觉层只把「分批参数落定 / 复位」翻译成这些事件；批数与缺口公式全部收口在
 * [NumbatchHost]，外部不得就地换算。
 */
sealed interface BatchEvent {

    /** 按起始号、总数、每批容量分批；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Split(
        val startNumber: Int,
        val totalCount: Int,
        val batchSize: Int,
        val nowMs: Long,
    ) : BatchEvent

    /** 复位：回到无分批初始态；累计统计不清零。 */
    data object Reset : BatchEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BatchStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
