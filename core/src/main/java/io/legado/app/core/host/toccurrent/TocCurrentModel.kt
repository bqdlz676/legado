package io.legado.app.core.host.toccurrent

/**
 * 当前章定位状态机模型（目录面板 · 当前章高亮与滚动锚点）。纯 JVM 纯数据，不持有任何
 * UI / 平台类型；本包独立声明自己的标记与状态枚举，不引用其他 host 包。
 */

/**
 * 章节引用。
 *
 * @property id 章节唯一标识。
 * @property index 在全量章节列表中的下标（全量下标，与折叠无关）。
 * @property title 章节标题。
 */
data class ChapterRef(
    val id: String,
    val index: Int,
    val title: String,
)

/**
 * 当前定位快照（不可变，外部只读）。
 *
 * @property currentId 当前章节 id；无定位时为 null。
 * @property scrollTarget 目标章节在全量列表中的下标；无定位时为 null。
 * @property volumeIndex 所在卷序号；无分卷信息时恒为 0。
 */
data class CurrentState(
    val currentId: String?,
    val scrollTarget: Int?,
    val volumeIndex: Int,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocCurrentHost]。 */
sealed interface CurrentEvent {
    /** 全量章节就绪；volumeBoundaries 为分卷边界章节下标，缺省表示整本一卷。 */
    data class SetChapters(
        val chapters: List<ChapterRef>,
        val volumeBoundaries: List<Int> = emptyList(),
    ) : CurrentEvent

    /** 阅读位置回调：chapterIndex 越界钳到边界，offsetRatio 钳到 [0,1]。 */
    data class ReadPosition(val chapterIndex: Int, val offsetRatio: Double) : CurrentEvent

    /** 目录点选章节；目标 id 不存在不动作。 */
    data class Select(val id: String) : CurrentEvent

    /** 章节数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : CurrentEvent
}

/** 本包内收口标记。[PLAIN] 常规；[CLAMPED] 下标或比例被钳制；[INVALID] 目标不存在；[DEGRADED] 数据被降级处置。 */
enum class CurrentMark { PLAIN, CLAMPED, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 常规；[Degraded] 章节缺失或 id 重复；[Empty] 零章节；[Failed] 数据缺失。
 */
enum class CurrentStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
