package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 新局引导状态机（GOTY 机制 M8 / 规格 MAP-GUIDE-01，纯 JVM）。
 *
 * 为什么纯 JVM：引导状态与主引擎状态解耦，不持时钟、随机、持久化 IO 或 Android / Compose 类型，
 * 可在普通 JVM 单测逐例断言；持久化位由壳层偏好存储外接，引擎自身不读写 Android 类型。
 *
 * 步骤序列对齐 M8 原文：选子 → 下令 → 推进一回合 → 观察接战/迷雾 → 打开详情卡 → 完成。
 * 转移由对应交互事件驱动；乱序 / 重复 / 无关事件停在原步不崩（幂等），不修改快照。
 */

/** 引导步骤；[DONE] 为终态，终态不再出提示。 */
enum class GuidanceStep {
    /** 第一步：选中一支军队（对应 selectPiece 交互位）。 */
    SELECT_PIECE,

    /** 第二步：为所选军队设定意图 / 下令（对应 issueOrder 交互位）。 */
    ISSUE_ORDER,

    /** 第三步：推进一回合（对应 host.step）。 */
    ADVANCE_ROUND,

    /** 第四步：观察接战 / 情报雾。 */
    OBSERVE_CONTACT,

    /** 第五步：打开军队详情卡（对应 showDetail / showInfo 交互位）。 */
    OPEN_DETAIL_CARD,

    /** 终态：引导走完。 */
    DONE,
}

/** 引导交互事件；与壳层既有交互位一一对应。 */
enum class GuidanceEvent {
    /** 选中一支军队。 */
    PIECE_SELECTED,

    /** 为所选军队设定意图 / 下令。 */
    ORDER_ISSUED,

    /** 推进一回合。 */
    ROUND_ADVANCED,

    /** 玩家在观察步确认已看到接战或情报雾。 */
    CONTACT_OBSERVED,

    /** 打开军队详情卡。 */
    DETAIL_CARD_OPENED,

    /** 玩家主动跳过引导；置终态，此后任何信号都不再触发提示。 */
    DISMISS,
}

/**
 * 观测信号：只读取基线真实可得字段，不修改快照。
 *
 * @param snapshot 当前回合快照；null 表示引导资源缺失 / 快照未下发，机器据此兜底不阻断进入。
 * @param intentSet 当前所选军队是否已设定意图；壳层从 CorpsView.intent 口径取真，供提示文案选用。
 */
data class GuidanceObservation(
    val snapshot: TurnSnapshot? = null,
    val intentSet: Boolean = false,
)

/**
 * 引导状态纯数据（M8：step / done / skipped 三件套）。
 *
 * @param step 当前引导步；[GuidanceStep.DONE] 为终态。
 * @param done 流程已走完；终态不再显示提示。
 * @param skipped 玩家主动跳过；跳过永久不再提示，除非新开局 [reset]。
 */
data class GuidanceMachine(
    val step: GuidanceStep = GuidanceStep.SELECT_PIECE,
    val done: Boolean = false,
    val skipped: Boolean = false,
) {
    /** 是否还应在 HUD 层挂引导提示：终态或跳过均不挂。 */
    val showPrompt: Boolean get() = !done && !skipped

    /**
     * 推进状态转移；返回新机器实例，本实例不被改写（纯函数，可重放、可复算）。
     *
     * @param event 本帧到达的交互事件；乱序 / 重复 / 无关事件停在原步，不抛异常。
     * @param observation 当前回合观测信号；观察步完成需有真实可观测事实，防止壳层乱发信号把引导跳走。
     */
    fun advance(
        event: GuidanceEvent,
        observation: GuidanceObservation = GuidanceObservation(),
    ): GuidanceMachine {
        // 终态 / 跳过：任何后续信号都被忽略，保证「跳过永不再提示」。
        if (done || skipped) return this
        return when (event) {
            GuidanceEvent.DISMISS -> GuidanceMachine(
                step = GuidanceStep.DONE,
                done = true,
                skipped = true,
            )

            GuidanceEvent.PIECE_SELECTED ->
                if (step == GuidanceStep.SELECT_PIECE) copy(step = GuidanceStep.ISSUE_ORDER) else this

            GuidanceEvent.ORDER_ISSUED ->
                if (step == GuidanceStep.ISSUE_ORDER) copy(step = GuidanceStep.ADVANCE_ROUND) else this

            GuidanceEvent.ROUND_ADVANCED ->
                if (step == GuidanceStep.ADVANCE_ROUND) copy(step = GuidanceStep.OBSERVE_CONTACT) else this

            GuidanceEvent.CONTACT_OBSERVED ->
                // 观察步必须有真实事实（事件 / 暴露接战 / 情报雾）才完成；信号陈旧或快照缺失则停留。
                if (step == GuidanceStep.OBSERVE_CONTACT && hasContactOrFog(observation)) {
                    copy(step = GuidanceStep.OPEN_DETAIL_CARD)
                } else {
                    this
                }

            GuidanceEvent.DETAIL_CARD_OPENED ->
                if (step == GuidanceStep.OPEN_DETAIL_CARD) {
                    copy(step = GuidanceStep.DONE, done = true)
                } else {
                    this
                }
        }
    }

    /** 新开局复位：清掉步骤 / 完成 / 跳过口径，引导从头再来。 */
    fun reset(): GuidanceMachine = GuidanceMachine()

    companion object {
        /**
         * 观察步是否有可看的事实：本回合事件条目、暴露（接战 / 穿越视野）或未观测情报雾任一存在即真。
         * 字段全部取自 [TurnSnapshot] / CorpsView 基线真实口径；快照缺失返回 false，不抛异常。
         */
        fun hasContactOrFog(observation: GuidanceObservation): Boolean {
            val snap = observation.snapshot ?: return false
            if (snap.events.isNotEmpty()) return true
            return snap.corps.any { it.exposed || !it.observed }
        }
    }
}
