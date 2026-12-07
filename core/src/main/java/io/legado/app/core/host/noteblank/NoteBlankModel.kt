package io.legado.app.core.host.noteblank

/**
 * 批注空态装配模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明事件与状态，
 * 不引用其他 host 包）。
 *
 * 主题：无批注 / 筛选无结果 / 加载失败三种空态，各自给文案键与清空筛选建议。
 */

/** 空态成因：无批注、筛选无结果、加载失败。 */
enum class BlankCause {
    NO_NOTES,
    NO_RESULT,
    LOAD_FAILED,
}

/**
 * 一张空态面孔（不可变，外部只读）。
 *
 * @property cause 成因枚举。
 * @property copyKey 文案键，供上层映射到本地化文案。
 * @property suggestion 建议动作文案。
 * @property suggestionEnabled 建议动作是否可点；仅筛选无结果态允许清空筛选。
 */
data class BlankFace(
    val cause: BlankCause,
    val copyKey: String,
    val suggestion: String,
    val suggestionEnabled: Boolean,
)

/** 宿主显式四态：Ready 装配一致；Degraded 成因与标志不一致；Empty 未呈现；Failed 装载失败。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件处置标记：PLAIN 通过；INVALID 非法支路；DEGRADED 有不一致收口。 */
enum class BlankMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 空态快照封闭集合（不可变）。 */
sealed interface BlankState {

    /** 空态装配完成且口径一致。 */
    data class Ready(
        val face: BlankFace,
    ) : BlankState

    /** 成因与伴随标志不一致（如无结果却声明无筛选），面孔仍可用但记损耗。 */
    data class Degraded(
        val face: BlankFace,
        val issue: String,
    ) : BlankState

    /** 尚未呈现空态，携带原因码。 */
    data class Empty(
        val reason: String,
    ) : BlankState

    /** 装载失败，携带可读原因。 */
    data class Failed(
        val reason: String,
    ) : BlankState
}

/** 事件封闭集合：动作只经此进入 [NoteBlankHost]。 */
sealed interface BlankEvent {

    /**
     * 呈现一张空态面孔。
     *
     * @param cause 成因。
     * @param hasFilter 当前是否挂着筛选条件；仅 [BlankCause.NO_RESULT] 消费此标志。
     * @param nowMs 调用时刻毫秒时间戳，由外部注入，Host 不读系统钟。
     */
    data class Present(
        val cause: BlankCause,
        val hasFilter: Boolean,
        val nowMs: Long,
    ) : BlankEvent

    /** 批注源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : BlankEvent

    /** 用户采纳清空筛选建议；只登记待执行动作，不改空态面孔。 */
    data object ClearFilters : BlankEvent

    /** 复位：清空面孔与待执行动作，回 Empty。 */
    data object Reset : BlankEvent
}
