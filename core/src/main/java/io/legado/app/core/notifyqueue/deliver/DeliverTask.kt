package io.legado.app.core.notifyqueue.deliver

/**
 * 待投递提醒任务：标识 + 到期时间 + 宽限窗 + 失败次数 + 上限。纯 JVM 不可变。
 *
 * @param key 任务标识；空白串由投递件整版拒绝，构造期不拦，便于边界态留痕。
 * @param dueMs 到期时间戳（毫秒，必须 > 0）；由调用方注入，本件不读系统时钟。
 * @param graceMs 过期宽限窗（毫秒，≥0）；到期后超过此窗仍未投递判已过期。
 * @param attempts 已失败次数（≥0）；回队计数在此基础上递增。
 * @param maxAttempts 最大失败次数（≥1）；达到后判废弃，不再回队。
 * @param payload 投递载荷 / 摘要，可空白；不参与判定分支。
 */
data class DeliverTask(
    val key: String,
    val dueMs: Long,
    val graceMs: Long,
    val attempts: Int,
    val maxAttempts: Int,
    val payload: String = "",
) {
    init {
        // 数值阈值在构造期即拒：非正 / 负值无法参与边界比较与回队计数，属数据损坏。
        require(dueMs > 0L) { "DeliverTask.dueMs 必须为正: $dueMs" }
        require(graceMs >= 0L) { "DeliverTask.graceMs 不得为负: $graceMs" }
        require(attempts >= 0) { "DeliverTask.attempts 不得为负: $attempts" }
        require(maxAttempts >= 1) { "DeliverTask.maxAttempts 必须 ≥1: $maxAttempts" }
    }
}
