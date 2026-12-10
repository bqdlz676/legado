package io.legado.app.ui.timeline.port

/**
 * FU-226 回合推进端口（乙组 W8 · 推演接缝）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-226。
 *
 * 口径：
 * - [tick] 为纯函数：不做 IO、不读时钟、不用随机数；同一 [TurnState] 加同一
 *   [TurnAction] 两次推进，结果逐字段相等。
 * - 入参快照不可变；推进不得改写调用方持有的原状态。
 *
 * 边界：本端口只定义回合推导接缝，不持有推演结论、不渲染分支；供
 * `CounterfactualHost` 一侧的 `TurnEngineBridge` 后续替换。
 */

/**
 * 回合快照（不可变）。
 *
 * @property round 回合号，从 0 起计。
 * @property phase 当前阶段文案（如“部署”“接战”“结算”）。
 * @property actors 参与方标识列表。
 */
data class TurnState(val round: Int, val phase: String, val actors: List<String>)

/** 回合动作密封面。 */
sealed interface TurnAction {
    /** 推进到下一回合。 */
    data object Advance : TurnAction

    /** 由指定参与方结算当前回合动作。 */
    data class Resolve(val actorId: String) : TurnAction
}

/** 回合推进端口。 */
interface TurnEnginePort {
    /**
     * 由当前快照 [state] 与动作 [action] 推导出下一回合快照。
     *
     * 纯函数口径：无 IO、无随机、无时钟依赖；同输入同输出，不改写入参状态。
     */
    fun tick(state: TurnState, action: TurnAction): TurnState
}
