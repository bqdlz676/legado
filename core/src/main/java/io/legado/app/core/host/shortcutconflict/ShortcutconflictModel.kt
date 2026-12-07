package io.legado.app.core.host.shortcutconflict

/**
 * 快捷键冲突检测模型。纯 JVM 纯数据，不持有平台类型；
 * 本包独立声明冲突对、状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 冲突口径：两条及以上映射落到同一稳定编码即冲突；
 * 同一编码下按登记先后成相邻对，建议解绑项取该组最后登记的动作。
 */

/**
 * 一条冲突对的不可变快照。
 *
 * @property code 冲突编码。
 * @property firstAction 先登记的动作标识。
 * @property secondAction 后登记的动作标识。
 */
data class ConflictPair(
    val code: Int,
    val firstAction: String,
    val secondAction: String,
)

/**
 * 冲突检测结果的不可变快照（外部只读）。
 *
 * @property pairs 全部冲突对，按编码与登记先后排列。
 * @property suggestUnbind 建议解绑项；无冲突时为空串。
 * @property pairCount 冲突对条数。
 * @property bindingCount 当前在册绑定条数。
 */
data class ConflictState(
    val pairs: List<ConflictPair>,
    val suggestUnbind: String,
    val pairCount: Int,
    val bindingCount: Int,
)

/** 事件封闭集合：壳层把绑定表换算成事件，迁移规则收口在 [ShortcutconflictHost]。 */
sealed interface ConflictEvent {
    /** 登记一条绑定；动作标识空白或编码为负落非法态。 */
    data class AddBinding(val actionId: String, val code: Int) : ConflictEvent

    /** 移除一条绑定；动作不存在按乱序拒收。 */
    data class RemoveBinding(val actionId: String) : ConflictEvent

    /** 重新扫描冲突；nowMs 入参代替系统钟。 */
    data class Evaluate(val nowMs: Long) : ConflictEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : ConflictEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ConflictMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 扫描出冲突对。 */
    CONFLICT,

    /** 本次扫描无冲突。 */
    CLEAR,

    /** 乱序 / 查无此项，拒收且不改快照。 */
    REJECTED,

    /** 非法入参：负编码 / 空标识 / 负时刻。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 有绑定且无冲突；
 * - [Degraded] 存在冲突对；
 * - [Empty] 尚无绑定样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class ConflictStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
