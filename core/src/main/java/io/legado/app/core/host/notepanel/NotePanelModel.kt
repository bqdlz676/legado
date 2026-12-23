package io.legado.app.core.host.notepanel

/**
 * 笔记面板状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用同批另外两包（pageturneffect / bookshelfedit）。
 *
 * 主线：数据装载与条目选择收口在
 * [io.legado.app.core.host.notepanel.NotePanelHost]，外部只消费不可变 [NotePanelState]。
 */

/**
 * 单条笔记。
 *
 * @property id 条目唯一标识。
 * @property chapterIndex 所属章节序号。
 * @property charOffset 章内字符偏移；同章节多条按此升序。
 * @property text 笔记正文，不参与判定。
 */
data class NoteEntry(
    val id: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val text: String,
)

/**
 * 笔记面板快照（不可变）。
 *
 * @property entries 当前条目表（已排序、已合并重复偏移）。
 * @property selectedId 当前选中条目 id；无选中为 null。
 * @property jumpTarget 待跳转章节序号；一次性，消费后清空。无待跳转为 null。
 */
data class NotePanelState(
    val entries: List<NoteEntry>,
    val selectedId: String?,
    val jumpTarget: Int?,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [NotePanelState]。 */
sealed interface NotePanelEvent {
    /** 数据装载完成；空表进 Empty，重复偏移已合并。 */
    data class DataReady(val entries: List<NoteEntry>) : NotePanelEvent

    /** 数据缺失；已有数据时进 Failed 并保留，无数据时进 Empty。 */
    data class DataMissing(val reason: String) : NotePanelEvent

    /** 选中指定条目；未知 id 拒绝。 */
    data class Select(val id: String) : NotePanelEvent

    /** 请求跳转：产出 jumpTarget=chapterIndex，保留当前 selectedId。 */
    data class Jump(val id: String) : NotePanelEvent

    /** 消费一次性跳转目标；无待跳转目标时拒绝，不可重复消费。 */
    data object ConsumeJump : NotePanelEvent

    /** 删除条目；未知 id 拒绝且不抛异常。 */
    data class Delete(val id: String) : NotePanelEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class NoteMark {
    /** 常规落账。 */
    PLAIN,

    /** 事件被拒绝（未知 id / 重复消费等）。 */
    REJECTED,

    /** 同章节重复 charOffset 已合并。 */
    MERGED,

    /** 入参非法，已落 Failed。 */
    INVALID,
}

/** 宿主显式状态：Ready / Degraded（有重复偏移已合并）/ Empty（无条目）/ Failed（数据缺失且已有数据）。 */
enum class NoteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
