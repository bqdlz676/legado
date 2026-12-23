package io.legado.app.port

import io.legado.app.core.port.TurnEnginePort
import io.legado.app.core.port.TurnEngineState
import io.legado.app.core.port.TurnResult

/**
 * [TurnEnginePort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做引擎推进缝的委托与结果透出，不重写积分 / 手势分类 / 终局裁决（R3）。
 * 被调件锚点（grep 命中的真实件）：
 *  - `core/src/main/java/io/legado/app/core/text/layout/spring/SpringStep.kt:32`
 *    `fun step(state: SpringState, spec: SpringSpec, dtMs: Double): Result` 单帧积分；
 *  - `core/src/main/java/io/legado/app/core/text/layout/spring/Converge.kt:51`
 *    `val stepResult = SpringStep.step(current, spec, dtMs)` 既有推进调用点；
 *  - `core/src/main/java/io/legado/app/core/gesture/PageTurnGestureClassifier.kt:28`
 *    `object PageTurnGestureClassifier` 手势分类器；
 *  - `core/src/main/java/io/legado/app/core/campaign/TurnAdvanceContract.kt`
 *    `interface TurnAdvanceContract` 回合推进契约。
 *
 * 降级口径：委托缺失时返回 moved=false 显式失败态，reason 留痕，不抛异常穿透。
 *
 * TODO(R3)：既有翻页 / 回合通道尚未暴露纯推进缝，本 Adapter 先透传注入引擎；
 * 待调用侧把 SpringStep / TurnAdvanceContract 推进点改认本接口后，再补引擎直挂。
 */
class TurnEnginePortAdapter(
    private val delegate: TurnEnginePort,
) : TurnEnginePort by delegate {

    /** 推进后状态透出；单位口径与端口一致（游标非负）。 */
    fun currentState(result: TurnResult): TurnEngineState = result.state

    /** 是否有效推进透出；`false` 对应边界未动 / 委托缺失的显式失败态。 */
    fun hasMoved(result: TurnResult): Boolean = result.moved
}
