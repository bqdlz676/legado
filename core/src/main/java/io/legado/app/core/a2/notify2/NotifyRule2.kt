package io.legado.app.core.a2.notify2

/** 通知类别：章节到期、更新可用、自设提醒、注疏待读。 */
enum class NotifyKind2 {
    CHAPTER_DUE,
    UPDATE_AVAILABLE,
    REMINDER,
    ANNOTATION_DUE,
}

/** 到期判定三态：未到期 / 已到期 / 超期未处理。 */
enum class NotifyDue2 {
    PENDING,
    DUE,
    OVERDUE,
}

/**
 * 一条待投递通知的只读快照。
 *
 * @param id 通知稳定标识，去重与已读抑制按它对齐
 * @param book 关联书籍标识
 * @param kind 通知类别
 * @param dueAt 到期时间戳（毫秒），判定时与传入 now 比较
 * @param title 通知标题文案
 */
data class NotifyItem2(
    val id: String,
    val book: String,
    val kind: NotifyKind2,
    val dueAt: Long,
    val title: String,
)

/**
 * 到期判定器：纯函数，传入当前时刻，不读系统时钟。
 *
 * 为什么 now 由外部传入：内核可测、可回放；静默时段与去重窗口归辅助件。
 */
object NotifyDueEvaluator2 {

    /**
     * 判定单条通知到期态。
     *
     * @param item 通知条目
     * @param now 当前时间戳（毫秒）
     * @param graceMillis 超期宽限；now 超出 dueAt 加该宽限才记 OVERDUE
     */
    fun evaluate(item: NotifyItem2, now: Long, graceMillis: Long = 0L): NotifyDue2 = when {
        now < item.dueAt -> NotifyDue2.PENDING
        now > item.dueAt + graceMillis -> NotifyDue2.OVERDUE
        else -> NotifyDue2.DUE
    }

    /** 是否已到期（DUE 或 OVERDUE 都算可投递）。 */
    fun isDue(item: NotifyItem2, now: Long, graceMillis: Long = 0L): Boolean =
        evaluate(item, now, graceMillis) != NotifyDue2.PENDING

    /** 批量筛出到期条目，保持入参顺序。 */
    fun filterDue(items: List<NotifyItem2>, now: Long, graceMillis: Long = 0L): List<NotifyItem2> =
        items.filter { isDue(it, now, graceMillis) }
}
