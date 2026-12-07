package io.legado.app.core.host.bmkblank2

/** 空态场景封闭集合：无书签 / 文本为空 / 全部坏行 / 非空态。 */
enum class Bmkblank2Scene {
    /** 非空态：内容可正常展示。 */
    NONE,

    /** 没有书签可导出。 */
    NO_BOOKMARKS,

    /** 导入文本为空。 */
    EMPTY_TEXT,

    /** 文本非空但全部是坏行。 */
    ALL_BAD_LINES,
}

/** 一条空态建议：文案键、建议动作、所属场景、严重级、是否可重试。 */
data class Bmkblank2Advice(
    val copyKey: String,
    val suggestion: String,
    val scene: Bmkblank2Scene,
    val severity: Int,
    val retryable: Boolean,
)

/** 一次评估结论：场景、建议、四类计数与评估时间。 */
data class Bmkblank2Result(
    val scene: Bmkblank2Scene,
    val advice: Bmkblank2Advice,
    val bookmarkCount: Int,
    val lineCount: Int,
    val goodCount: Int,
    val badCount: Int,
    val checkedAtMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Bmkblank2HostState {
    /** 内容正常且无坏行痕迹。 */
    Ready,

    /** 内容可用但伴随坏行等降级痕迹。 */
    Degraded,

    /** 无书签或空文本，等待用户补内容。 */
    Empty,

    /** 全部坏行或入参计数非法。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，空态判定收口在 Host。 */
sealed interface Bmkblank2Event {

    /** 发起一次评估：书签数、行数、好行数、坏行数；nowMs 由外部携带。 */
    data class Assess(
        val bookmarkCount: Int,
        val lineCount: Int,
        val goodCount: Int,
        val badCount: Int,
        val nowMs: Long,
    ) : Bmkblank2Event

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : Bmkblank2Event
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未评估时 latest 取一条全零占位结论，不做 null 兜底。
 */
data class Bmkblank2State(
    val latest: Bmkblank2Result,
    val history: List<Bmkblank2Result>,
)
