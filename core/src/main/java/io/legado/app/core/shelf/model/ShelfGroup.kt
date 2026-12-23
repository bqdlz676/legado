package io.legado.app.core.shelf.model

/**
 * 阅读状态四态：在读 / 未读 / 已读完 / 搁置。
 *
 * 与既有 root 包 ShelfGroupPolicy 的分组口径互不引用：本枚举只服务书架领域层的状态桶，
 * 纯函数分类见 [groupOf]，不依赖平台类型。
 */
enum class ShelfGroup { Reading, Unread, Finished, Stalled }

/**
 * 由进度、未读数、闲置天数推导状态桶；规则写死，按下列优先序首条命中即返回：
 * 1. 读完（progress ≥ 1f）→ [ShelfGroup.Finished]；
 * 2. 在读（0 < progress < 1）且未读 > 0 → [ShelfGroup.Reading]；
 * 3. 闲置 ≥ [STALL_DAYS] 天且未读完 → [ShelfGroup.Stalled]；
 * 4. 其余 → [ShelfGroup.Unread]。
 *
 * 为什么 Reading 优先于 Stalled：仍有未读章节在跟进的书，即使闲置偏久，口径上仍记在读；
 * 搁置判定留给未读已清零、长期未动的条目。纯函数：同输入两次调用结果一致。
 *
 * @param progress 阅读进度，调用方应先经 ShelfBook.normalized 夹回 [0,1]
 * @param unread 未读章节数；负值按 0 计
 * @param daysIdle 距上次阅读的闲置天数；负数按未闲置处理
 */
fun groupOf(progress: Float, unread: Int, daysIdle: Int): ShelfGroup {
    val idle = if (daysIdle < 0) 0 else daysIdle
    return when {
        progress >= 1f -> ShelfGroup.Finished
        progress > 0f && unread > 0 -> ShelfGroup.Reading
        idle >= STALL_DAYS && progress < 1f -> ShelfGroup.Stalled
        else -> ShelfGroup.Unread
    }
}

/** 搁置阈值：闲置满 30 天且未读完进 Stalled；阈值集中此处，不在分支里散落魔法数。 */
private const val STALL_DAYS: Int = 30
