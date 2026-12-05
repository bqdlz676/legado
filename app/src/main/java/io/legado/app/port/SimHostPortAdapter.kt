package io.legado.app.port

import io.legado.app.core.port.SimHostPort
import io.legado.app.core.port.SimHostState

/**
 * [SimHostPort] 的 app 侧桥接实现：把逐回合宿主快照接到既有回放状态通道。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/map/globe/replay/ReplayState.kt:19`
 *   `class ReplayState(campaigns, powers)` 既有回放状态件；
 * - `ReplayState.kt:54` `fun seek(turnValue: Double)` 既有时刻拖拽定位；
 * - `ReplayState.kt:64` `fun update(dt: Double, turnsPerSec: Double)` 既有帧推进；
 * - `app/src/main/java/io/legado/app/ui/map/globe/scene/GlobeScene.kt:28`
 *   `val replay: ReplayState = ReplayState()` 场景内回放件装配；
 * - `app/src/main/java/io/legado/app/ui/map/globe/GlobeController.kt:118`
 *   `fun seekTurn(turn: Double) = scene.replay.seek(turn)` 控制器定位出口。
 *
 * 〔接线口径〕本 Adapter 委托端口推进 / 寻址快照；既有回放件调用归 ReplayState 通道，
 * 本件不改既有调用行。
 *
 * 〔未命中显式失败〕既有 ReplayState 只存连续浮点 `turn`，未暴露「按回合索引的历史快照」
 * 独立槽：逐回合历史挂接留 TODO(R3)；未寻址到的回合经 [SimHostState.unresolved] 透出，
 * 不在 Adapter 内自造历史回放表。
 */
class SimHostPortAdapter(
    private val delegate: SimHostPort,
) : SimHostPort by delegate {

    /** 当前快照透出给场景层；回合号 / 日志链 / 变更清单口径与端口一致。 */
    fun currentState(): SimHostState = delegate.snapshot()

    /** 按回合号寻址；未命中由委托落未解决态，不外抛异常。 */
    fun seekTo(round: Int): SimHostState = delegate.seek(round)
}
