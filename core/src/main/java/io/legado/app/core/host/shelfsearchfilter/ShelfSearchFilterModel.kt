package io.legado.app.core.host.shelfsearchfilter

/**
 * 书架搜索过滤模型（包 C）。
 *
 * 解决什么：书架条目先按阅读进度档位粗筛，再按关键字对书名 / 作者做大小写不敏感包含匹配，
 * 输出不可变快照供界面侧渲染「无匹配」态。纯 JVM 纯数据，不碰数据库与控件，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - 档位粗筛：UNREAD 进度 0；READING 进度 0<p<100；FINISHED 进度 ≥100（判据①）；
 * - 关键字首尾 trim、连续空格折叠，计 normalized（判据②）；
 * - matched 恒等于过滤结果条数，不与源全量混淆（判据③）；
 * - AUTHOR 档位下关键字只匹配作者，计 authorOnly（判据④）；
 * - 结果为空仍是 Ready，「无匹配」由界面读 matched=0（判据⑤）；
 * - 三态 Ready / Degraded(有 normalized) / Empty(源数据为空) / Failed（判据⑥）。
 */

/** 过滤档位：全部 / 未读 / 在读 / 已完结 / 按作者。 */
enum class FilterKind {
    ALL,
    UNREAD,
    READING,
    FINISHED,
    AUTHOR,
}

/**
 * 书架条目行（注意类名用 [FilterRow]，避免与既有 `ShelfRow` 同名冲突）。
 *
 * @property id 条目标识。
 * @property title 书名。
 * @property author 作者；未知为 null。
 * @property progress 阅读进度 0..100。
 * @property groupId 所在分组；无分组为 null。
 */
data class FilterRow(
    val id: String,
    val title: String,
    val author: String?,
    val progress: Int,
    val groupId: String?,
)

/**
 * 过滤快照（不可变，外部只读）。
 *
 * @property kind 当前档位。
 * @property keyword 归一化后的关键字；空串表示不按关键字过滤。
 * @property rows 过滤结果条目。
 * @property matched 过滤结果条数，恒等于 [rows].size。
 */
data class FilterState(
    val kind: FilterKind,
    val keyword: String,
    val rows: List<FilterRow>,
    val matched: Int,
) {

    companion object {
        /** 进度满档：达到此进度判 FINISHED。 */
        const val PROGRESS_FINISHED: Int = 100

        /** 空快照：ALL 档、空关键字、空结果。 */
        val Empty: FilterState = FilterState(
            kind = FilterKind.ALL,
            keyword = "",
            rows = emptyList(),
            matched = 0,
        )
    }
}

/** 过滤事件封闭集合：迁移规则收口在 [ShelfSearchFilterHost]。 */
sealed interface FilterEvent {

    /** 新到一批书架条目；空表进 Empty 态。 */
    data class DataReady(val rows: List<FilterRow>) : FilterEvent

    /** 切换过滤档位。 */
    data class SetKind(val kind: FilterKind) : FilterEvent

    /** 输入关键字；Host 负责 trim 与空格折叠。 */
    data class SetKeyword(val kw: String) : FilterEvent

    /** 回到初始空快照；累计统计不清零。 */
    data object Reset : FilterEvent
}

/** 宿主显式状态：Ready / Degraded(有 normalized) / Empty(源数据为空) / Failed。 */
enum class FilterStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class FilterMark {
    PLAIN,
    NORMALIZED,
    AUTHOR_ONLY,
    INVALID,
    REJECTED,
}
