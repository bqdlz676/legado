package io.legado.app.core.audio.ttsplan.queue

/**
 * 播放队列操作结论封闭族（纯 JVM）。
 *
 * 为什么存在：队列每步操作都要给出明确结论——入队结果、删除结果、导航结果、空队列
 * 空态、不可受理；空态单独成支，禁止崩溃或返回 null 让上层猜。
 */
sealed interface QueueVerdict {

    /** 入队结果：当前全量队列、本次新增项、被去重跳过的 id。 */
    data class Enqueued(
        val items: List<QueueItem>,
        val added: List<QueueItem>,
        val duplicatesSkipped: List<String>,
    ) : QueueVerdict

    /** 删除结果：剩余队列、被删项（无则 null）、删除后选中的下一项。 */
    data class Removed(
        val items: List<QueueItem>,
        val removed: QueueItem?,
        val next: QueueItem?,
        val reason: String,
    ) : QueueVerdict

    /** 导航结果：当前项、下一项、当前模式与选择原因。 */
    data class Navigated(
        val current: QueueItem?,
        val next: QueueItem?,
        val mode: QueueMode,
        val reason: String,
    ) : QueueVerdict

    /** 空队列空态：队列无项，导航 / 删除均不可执行；带原因，禁崩溃。 */
    data class EmptyQueue(val reason: String) : QueueVerdict

    /** 不可受理：入参非法（空 id 等），原样拒绝不兜底。 */
    data class Rejected(val reason: String) : QueueVerdict
}
