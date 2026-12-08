package io.legado.app.core.srsreview.queue

import io.legado.app.core.srsreview.item.ReviewItem

/**
 * 复习队列条目：把到期卡片与它的逾期时长绑定，供排序与新老卡配额分桶使用。
 * 纯数据载体；逾期时长由编排器按 nowMs - dueAtMs 计算后填入。
 */
data class QueueEntry(
    val item: ReviewItem,  // 排队的复习卡片
    val overdueMs: Long     // 逾期毫秒数：nowMs - dueAtMs；0 表示刚到期，未到期卡不会进入本队列
)
