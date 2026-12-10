package io.legado.app.core.srsreview.item

/**
 * 生词复习卡片：承载卡片身份、记忆强度、当前间隔、到期时间与遗忘次数。
 * 纯数据载体，不持有时钟、不做调度，所有时间由外部 nowMs 入参推导。
 */
data class ReviewItem(
    val id: String,          // 卡片唯一标识：回源定位用，不参与排序
    val term: String,        // 待复习词条原文：展示与查重用
    val ease: Float,         // SM-2 简化强度系数：夹在 1.3..2.8，决定间隔增长倍率
    val intervalDays: Int,    // 当前复习间隔（天）：0 表示尚未作答的新增卡
    val dueAtMs: Long,       // 下次到期时间戳（毫秒）：由 nowMs 入参推导，内部不读系统时钟
    val lapses: Int          // 连续遗忘次数：grade<3 时累加，供后续难卡加权使用
)
