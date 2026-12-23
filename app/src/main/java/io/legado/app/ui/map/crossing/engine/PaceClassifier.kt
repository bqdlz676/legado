package io.legado.app.ui.map.crossing.engine

import io.legado.app.help.audio.bgm.BgmPhase
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 节奏阶段裁决（规格 M7「节奏阶段裁决」，沙盘推演-GOTY标杆设计-20261218.md:186-202）。
 *
 * 把回放页私有反推口径（replay/ReplayScreen.kt:233-240）沉到纯 JVM：只读回合快照，
 * 输出既有六路径枚举 [BgmPhase]。枚举单源复用 `help/audio/bgm/BgmPhase.kt`，本层不新建
 * 同义枚举；不持运行态、不改时钟、不取随机、不修改快照、不接 BgmController 与 UI。
 *
 * 判据顺序对齐 `BgmController.resolvePhase`（BgmController.kt:239-257），仅把输入从
 * `TurnResult` 换成活栈 [TurnSnapshot]：
 * 1. 战役已结束（`status != ONGOING`，口径同 `VictoryChecker.Outcome.finished`
 *    VictoryChecker.kt:26）：
 *    - 上一阶段已在战后轨（POST_WIN / POST_LOSE）或已在收尾轨 → FINALE；
 *      定格收尾第二读，对齐 `BgmController.finale()` 由宿主定格通知的既有口径
 *      （BgmController.kt:131-142），FINALE 不由单帧快照凭空推断。
 *    - 否则按胜方与己方对照分流 POST_WIN / POST_LOSE；胜方字段缺失 → 回落 MARCH 不抛。
 * 2. 进行中：本回合有遭遇战事件 → CLASH；回合 0 且无接触 → DEPLOY；任一军本回合有规划
 *    路线 → MARCH；无任何事实可读 → 回落 MARCH。
 *
 * 边界：快照为 null、胜方为空、军队 / 事件列表为空均不抛异常，按保守档回落。
 */
object PaceClassifier {

    /**
     * 遭遇战事件文案前缀（与 CampaignController 遭遇日志写入口径一致，
     * CampaignController.kt:651 起 `log("遭遇战：...")`；事件条目无结构化交战旗标，
     * 快照层仅此一个可读的交战事实，故按前缀识别，不反推阵营归属）。
     */
    private const val CLASH_EVENT_PREFIX = "遭遇战"

    /**
     * 裁决当前节奏阶段。
     *
     * @param snapshot 本回合快照；null 视为空快照，回落 [BgmPhase.MARCH]。
     * @param ownSideId 己方阵营 id；null 时终局对照沿用控制器既有降级口径（见下文分流注释）。
     * @param previous 上一阶段；仅用于终局第二读判定 FINALE（战后轨 → 收尾轨），
     *   不参与回合内分流；首次调用可传 null。
     */
    fun classify(
        snapshot: TurnSnapshot?,
        ownSideId: String?,
        previous: BgmPhase?,
    ): BgmPhase {
        if (snapshot == null) return BgmPhase.MARCH

        if (snapshot.status != BattleStatus.ONGOING) {
            return classifyFinished(snapshot, ownSideId, previous)
        }

        if (hasClash(snapshot)) return BgmPhase.CLASH
        if (snapshot.turn == 0) return BgmPhase.DEPLOY
        if (hasMarch(snapshot)) return BgmPhase.MARCH
        return BgmPhase.MARCH
    }

    /**
     * 终局分流：战后轨之后的第二读进 FINALE；首读按胜方对照 POST_WIN / POST_LOSE。
     * 己方未绑定（ownSideId == null）沿用 `BgmController.resolvePhase` 降级口径判 POST_WIN
     * （BgmController.kt:244-250）：可观测告警由控制器侧既有链路承担，本纯函数层不另造告警通道。
     */
    private fun classifyFinished(
        snapshot: TurnSnapshot,
        ownSideId: String?,
        previous: BgmPhase?,
    ): BgmPhase {
        if (previous == BgmPhase.FINALE) return BgmPhase.FINALE
        if (previous == BgmPhase.POST_WIN || previous == BgmPhase.POST_LOSE) return BgmPhase.FINALE

        val winner = snapshot.winnerSide ?: return BgmPhase.MARCH
        return if (ownSideId == null || ownSideId == winner) {
            BgmPhase.POST_WIN
        } else {
            BgmPhase.POST_LOSE
        }
    }

    /** 本回合是否有遭遇交战：事件流中出现遭遇战条目即视为接战。 */
    private fun hasClash(snapshot: TurnSnapshot): Boolean =
        snapshot.events.any { it.text.startsWith(CLASH_EVENT_PREFIX) }

    /** 本回合是否有行军：任一存活军快照带规划路线（路线即壳层行军线数据源）。 */
    private fun hasMarch(snapshot: TurnSnapshot): Boolean =
        snapshot.corps.any { it.route.isNotEmpty() }
}
