package io.legado.app.core.notifyqueue.queueitem

/**
 * 提醒队列单条条目：标识 + 优先级 + 到期时间 + 入队时间 + 取消标记。纯 JVM 不可变。
 *
 * 为什么优先级与到期时间都落条目上：复合排序（见 [QueueOrder]）需要两个键同时参与，
 * 任一键外置都会让排序件回查索引，破坏纯函数确定性。
 *
 * @param key 稳定标识；空白串由队列准备件 [QueueDedupe] 整版拒绝，构造期不拦，便于边界态留痕。
 * @param priority 优先级，数值越大越先出队；同优先级再比到期时间。
 * @param dueMs 到期时间戳（毫秒，必须 > 0）；由调用方注入，本件不读系统时钟。
 * @param issuedMs 入队时间戳（毫秒，必须 > 0）；同键去重时据此判「最新」。
 * @param canceled 取消标记；true 表示条目已撤销，由队列件剔出活动队列，不改写原条目。
 * @param body 人读摘要，可空白；不参与判定分支。
 */
data class QueueItem(
    val key: String,
    val priority: Int,
    val dueMs: Long,
    val issuedMs: Long,
    val canceled: Boolean = false,
    val body: String = "",
) {
    init {
        // 时间戳非正则拒：到期 / 入队时间为 0 或负数无法参与排序与去重比较，属数据损坏而非空态。
        require(dueMs > 0L) { "QueueItem.dueMs 必须为正: $dueMs" }
        require(issuedMs > 0L) { "QueueItem.issuedMs 必须为正: $issuedMs" }
    }

    /** 是否仍有效可入队；取消标记只剔出活动队列，条目不就地删除，便于留痕回放。 */
    fun active(): Boolean = !canceled
}
