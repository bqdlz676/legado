package io.legado.app.core.host.ttsqueue

/**
 * 朗读队列模型：纯 JVM 纯数据，不持有 UI / 平台类型；
 * 本包独立声明记录、快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：队内条目按（章下标，章内偏移）升序；取下一个即出队首条；
 * 打断时挂起当前条目，恢复时回到挂起条目；本章耗尽后自然跨章到下一章首条。
 */

/** 朗读条目（不可变，外部只读）。 */
data class QueueItem(
    val itemId: String,
    val chapterIndex: Int,
    val offset: Int,
    val text: String,
)

/** 宿主快照（不可变，外部只读）；队列为空时当前与挂起条目均为空占位。 */
data class QueueState(
    val items: List<QueueItem>,
    val current: QueueItem?,
    val held: QueueItem?,
    val interrupted: Boolean,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TtsqueueHost]。 */
sealed interface QueueEvent {
    /** 插入一条朗读条目；章下标 / 偏移为负或标识 / 文本为空落 Failed。 */
    data class Enqueue(
        val item: QueueItem,
    ) : QueueEvent

    /** 取下一个朗读条目；nowMs 由壳层传入，本包不读系统钟。 */
    data class Next(
        val nowMs: Long,
    ) : QueueEvent

    /** 打断当前朗读，条目挂起等待恢复。 */
    data class Interrupt(
        val nowMs: Long,
    ) : QueueEvent

    /** 从挂起条目恢复朗读。 */
    data class Resume(
        val nowMs: Long,
    ) : QueueEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : QueueEvent
}

/** 条目处置标记：PLAIN 常规；NEXT 出队；ADVANCED 跨章；INTERRUPTED 打断；RESUMED 恢复；EMPTY 空队；INVALID 非法。 */
enum class QueueMark {
    PLAIN,
    NEXT,
    ADVANCED,
    INTERRUPTED,
    RESUMED,
    EMPTY,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过打断恢复；[Empty] 队列无条目；[Failed] 参数非法。
 */
sealed interface QueueStage {

    data object Ready : QueueStage

    data object Degraded : QueueStage

    data object Empty : QueueStage

    data object Failed : QueueStage
}
