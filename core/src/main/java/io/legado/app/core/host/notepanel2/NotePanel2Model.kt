package io.legado.app.core.host.notepanel2

/**
 * 批注笔记面板装配模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明事件与状态，
 * 不引用其他 host 包）。
 *
 * 消歧说明：目录为 `notepanel2`（`2` 后缀系同名避撞约定），与既有 `host/notepanel`
 * 包（条目选择 / 待跳转口径）分属两包，互不 import；本包领域符号为 `Panel2*`。
 *
 * 主题：面板条目按章节号分组，组内按章内位置升序，每组给出标题与条目数。
 */

/**
 * 一条面板条目。
 *
 * @property id 条目唯一标识；完全同 id 只保留首条。
 * @property chapterIndex 章节序号（非负，非法值在 Host 侧拒收）。
 * @property offset 章内字符偏移（非负，非法值在 Host 侧拒收）。
 * @property text 条目正文，不参与分组与排序判定。
 */
data class Panel2Entry(
    val id: String,
    val chapterIndex: Int,
    val offset: Int,
    val text: String,
)

/**
 * 一个章节分组（不可变，外部只读）。
 *
 * @property chapterIndex 章节序号。
 * @property title 组标题，由章节序号派生，格式固定。
 * @property entries 组内条目，已按偏移升序。
 * @property count 组内条目数，恒等于 [entries] 长度。
 */
data class Panel2Group(
    val chapterIndex: Int,
    val title: String,
    val entries: List<Panel2Entry>,
    val count: Int,
)

/** 宿主显式四态：Ready 常规；Degraded 有拒收或去重；Empty 零条目；Failed 装载失败。 */
enum class Panel2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件处置标记：PLAIN 通过；INVALID 非法支路；DEGRADED 有损耗收口。 */
enum class Panel2Mark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 面板快照封闭集合（不可变）。外部只消费状态，不就地改字段。
 */
sealed interface Panel2State {

    /** 装配完成：groups 按章节号升序，组内按偏移升序。 */
    data class Ready(
        val groups: List<Panel2Group>,
        val totalCount: Int,
    ) : Panel2State

    /** 有损耗收口：条目被拒收或同 id 去重，分组口径与 [Ready] 一致。 */
    data class Degraded(
        val groups: List<Panel2Group>,
        val totalCount: Int,
        val issue: String,
    ) : Panel2State

    /** 零条目或装载后无可展示内容，携带原因码。 */
    data class Empty(
        val reason: String,
    ) : Panel2State

    /** 装载失败，携带可读原因。 */
    data class Failed(
        val reason: String,
    ) : Panel2State
}

/** 事件封闭集合：动作只经此进入 [NotePanel2Host]。 */
sealed interface Panel2Event {

    /** 条目全量就绪（全量替换，先去重、再拒收非法坐标、最后分组）。 */
    data class DataReady(val list: List<Panel2Entry>) : Panel2Event

    /** 条目源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : Panel2Event

    /** 复位：清空条目与分组，回 Empty。 */
    data object Reset : Panel2Event
}
