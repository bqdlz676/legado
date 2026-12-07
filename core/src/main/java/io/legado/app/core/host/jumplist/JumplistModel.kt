package io.legado.app.core.host.jumplist

/**
 * 跳转历史栈模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：历史分「过去栈」与「前进栈」，当前位置为过去栈栈顶；新跳转清空前进栈，
 * 后退把当前位置移入前进栈，前进再取回。容量超限时淘汰最旧条目。
 */

/**
 * 一条历史条目：章节号、章内百分比与注入时间戳。
 *
 * @property chapter 章节号（1 起）。
 * @property percent 章内百分比，0..100。
 * @property stamp 入栈时注入的时间戳；不读系统钟。
 */
data class JumpEntry(
    val chapter: Int,
    val percent: Int,
    val stamp: Long,
)

/**
 * 历史栈只读快照。
 *
 * @property entries 过去栈条目，旧 → 新。
 * @property currentIndex 当前条目在过去栈中的下标；无当前条目时为 -1。
 * @property backCount 可后退步数。
 * @property forwardCount 可前进步数。
 * @property hasCurrent 是否存在当前条目。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class ListState(
    val entries: List<JumpEntry>,
    val currentIndex: Int,
    val backCount: Int,
    val forwardCount: Int,
    val hasCurrent: Boolean,
    val reason: String,
)

/** 处置标记：OK 直出；EVICTED 容量淘汰；CLAMPED 百分比钳位；INVALID 条目非法。 */
enum class ListMark {

    OK,
    EVICTED,
    CLAMPED,
    INVALID,
}

/**
 * 历史栈状态机输入事件封闭集合。
 *
 * 视觉层只把「新跳转 / 后退 / 前进 / 复位」翻译成这些事件；栈序与淘汰规则
 * 全部收口在 [JumplistHost]，外部不得就地改栈。
 */
sealed interface ListEvent {

    /** 记录一次新的跳转位置。 */
    data class Push(
        val chapter: Int,
        val percent: Int,
        val nowMs: Long,
    ) : ListEvent

    /** 后退一步。 */
    data object Back : ListEvent

    /** 前进一步。 */
    data object Forward : ListEvent

    /** 复位：清空两栈；累计统计不清零。 */
    data object Reset : ListEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ListStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
