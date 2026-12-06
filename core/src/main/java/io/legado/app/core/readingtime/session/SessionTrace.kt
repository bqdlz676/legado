package io.legado.app.core.readingtime.session

/**
 * 会话切分过程中被剔除 / 被钳制记录的留痕载体。
 *
 * 为什么噪声与钳制也要留痕：单页点击、越界阈值若静默丢弃，时长对账时累计值与原始
 * 曝光流对不上；上游凭这份痕迹回查脏数据来源，而不是靠猜。
 */
data class SessionTrace(
    /** 判定分支常量，见 [SessionSplitter] 的 REASON_* 常量。 */
    val reason: String,
    /** 关联页标识；阈值钳制类分支可能为空串。 */
    val pageId: String,
    /** 关联曝光时刻纪元毫秒；阈值钳制类分支为 0。 */
    val seenAtMs: Long,
    /** 一句话说明，便于回源定位。 */
    val detail: String,
)
