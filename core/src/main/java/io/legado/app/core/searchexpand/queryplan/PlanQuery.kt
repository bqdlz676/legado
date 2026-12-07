package io.legado.app.core.searchexpand.queryplan

/**
 * 一次查询规划请求（查询规划包输入模型，纯 JVM 不可变值）。
 *
 * @param originalIndex 在原始请求序列中的下标；空白剔除留痕凭它回源，重排后不许丢
 * @param rawText 查询原文；`null`、纯半角 / 全角空白按空白请求落空态并留痕
 * @param plannedAt 请求时刻毫秒戳；由上游入参带入，本包不读系统钟、不生成时刻，
 * 保证同输入两次调用结论一致
 */
data class PlanQuery(
    val originalIndex: Int,
    val rawText: String?,
    val plannedAt: Long,
)
