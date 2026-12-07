package io.legado.app.core.host.sourcestate

/**
 * 书源启停状态机模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明全部类型）。
 *
 * 状态口径：单条切换与批量切换都收口在宿主；外部只发事件，最终状态与变更数
 * 由宿主统一计算，不在视图层就地改条目。
 */

/** 书源三态：启用 / 停用 / 暂停。 */
enum class SourceToggle {

    Enabled,
    Disabled,
    Paused,
}

/**
 * 单条书源当前状态条目。
 *
 * @property id 书源唯一标识
 * @property toggle 当前启停状态
 */
data class StateEntry(
    val id: String,
    val toggle: SourceToggle,
)

/** 状态机结果显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface StateHostState {

    /** 全部引用均可解析。 */
    data class Ready(
        val entries: List<StateEntry>,
        val changed: Int,
        val missing: Int,
    ) : StateHostState

    /** 批量切换中有未解析标识；可解析部分照常落库。 */
    data class Degraded(
        val entries: List<StateEntry>,
        val changed: Int,
        val missing: Int,
    ) : StateHostState

    /** 无书源条目，数据链路正常。 */
    data class Empty(
        val entries: List<StateEntry>,
        val changed: Int,
        val missing: Int,
    ) : StateHostState

    /** 数据缺失：携带可读原因，终端态驳回后续事件。 */
    data class Failed(
        val reason: String,
    ) : StateHostState
}

/** 回执标记：OK 全合规；INVALID 终端态驳回或单条引用未解析。 */
enum class StateMark {

    OK,
    INVALID,
}

/** 状态机输入事件封闭集合。 */
sealed interface StateEvent {

    /** 数据就绪：替换内部全量条目。 */
    data class DataReady(
        val entries: List<StateEntry>,
    ) : StateEvent

    /** 数据缺失：进入 Failed 态。 */
    data class DataMissing(
        val reason: String,
    ) : StateEvent

    /** 单条置为启用；标识未解析记 rejected。 */
    data class SetEnabled(
        val id: String,
    ) : StateEvent

    /** 单条置为停用；标识未解析记 rejected。 */
    data class SetDisabled(
        val id: String,
    ) : StateEvent

    /** 单条置为暂停；标识未解析记 rejected。 */
    data class SetPaused(
        val id: String,
    ) : StateEvent

    /** 批量置为目标态；未解析标识计入 missing。 */
    data class BulkSet(
        val target: SourceToggle,
        val ids: List<String>,
    ) : StateEvent

    /** 复位：条目清空。 */
    data object Reset : StateEvent
}
