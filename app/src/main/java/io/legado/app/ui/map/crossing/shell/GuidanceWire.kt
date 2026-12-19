package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.GuidanceObservation
import io.legado.app.ui.map.crossing.engine.GuidanceStep
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 引导壳层纯函数接线（P3-16）：步骤 → 提示文案 / 按钮显隐 / 观测信号装配。
 *
 * 为什么纯 JVM：本层不持 Compose / Android 类型，文案与显隐口径可在普通 JVM 单测逐例锁定；
 * 状态转移口径全部归 [io.legado.app.ui.map.crossing.engine.GuidanceMachine]，
 * 本层只做只读映射，不另判步骤、不伪造观测事实。
 */
internal object GuidanceWire {

    /** 步骤 → HUD 提示短句；[GuidanceStep.DONE] 为终态，返回空串不挂提示。 */
    fun promptFor(step: GuidanceStep): String = when (step) {
        GuidanceStep.SELECT_PIECE -> "点选一名部队，开始部署"
        GuidanceStep.ISSUE_ORDER -> "为所选部队设定行动意图"
        GuidanceStep.ADVANCE_ROUND -> "推进一回合，看战局变化"
        GuidanceStep.OBSERVE_CONTACT -> "观察接战或情报雾，确认后点已观察"
        GuidanceStep.OPEN_DETAIL_CARD -> "点开一名部队的详情卡查看"
        GuidanceStep.DONE -> ""
    }

    /** 仅观察步挂「已观察」确认按钮；其余步骤不给确认入口。 */
    fun showConfirm(step: GuidanceStep): Boolean = step == GuidanceStep.OBSERVE_CONTACT

    /** 未走完的步骤都挂跳过入口；终态由状态机 showPrompt 收口，本层只按步骤显隐。 */
    fun showDismiss(step: GuidanceStep): Boolean = step != GuidanceStep.DONE

    /** 观测信号装配：快照缺失回落 null，intentSet 如实透传，不补默认事实。 */
    fun observation(snapshot: TurnSnapshot?, intentSet: Boolean): GuidanceObservation =
        GuidanceObservation(snapshot = snapshot, intentSet = intentSet)
}
