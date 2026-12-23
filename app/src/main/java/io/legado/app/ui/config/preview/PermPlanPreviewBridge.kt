package io.legado.app.ui.config.preview

import io.legado.app.core.host.permplan.ask.AskDecision
import io.legado.app.core.host.permplan.ask.AskPolicy
import io.legado.app.core.host.permplan.ask.AskTiming
import io.legado.app.core.host.permplan.ask.PermKind
import io.legado.app.core.host.permplan.ask.defaultTimingFor
import io.legado.app.core.host.permplan.deny.DenyCopy
import io.legado.app.core.host.permplan.deny.DenyPick
import io.legado.app.core.host.permplan.state.PermAudit
import io.legado.app.core.host.permplan.state.PermAuditRecorder
import io.legado.app.core.host.permplan.state.PermPersist
import io.legado.app.core.host.permplan.state.PermState

/**
 * 权限申请计划面板桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 时机档（[defaultTimingFor]）、本轮是否弹（[AskPolicy.decide]）、拒绝后降级路径
 *  （[DenyPick] + [DenyCopy]）全部留在 core permplan；本桥只按场景组装顺序与理由上屏。
 *  - 只展示计划：不发起任何平台权限申请，不写系统授权结果，不接既有权限链路。
 *
 * 持有方式：审计记录器为桥内部私有字段；事件单向进 [recorder]，快照经只读访问器回读。
 * 初始为空态：无场景、无计划行、审计空基线。
 */
class PermPlanPreviewBridge(
    private var recorder: PermAuditRecorder = PermAuditRecorder(),
) {

    /** 计划场景：决定各类权限的历史结论画像。 */
    enum class PlanScenario {

        /** 首装：各类均未问过。 */
        FRESH_INSTALL,

        /** 用户主动触发功能：带手势评估。 */
        FIRST_USE,

        /** 拒绝过一次：非主动触发时不重复弹。 */
        DENIED_ONCE,

        /** 多次拒绝：收口为设置页引导。 */
        DENIED_MULTIPLE,
    }

    /**
     * 一条计划行上屏模型（app 纯数据）。
     *
     * @param kind 权限种类。
     * @param timing core 推导的默认时机档。
     * @param decision core 本轮裁决。
     * @param state 该类当前态（场景画像或播种快照）。
     * @param reason 裁决人读理由。
     * @param denyNote 降级说明；未拒绝类为 null。
     */
    data class PlanRow(
        val kind: PermKind,
        val timing: AskTiming,
        val decision: AskDecision,
        val state: PermState,
        val reason: String,
        val denyNote: String?,
    )

    /**
     * 面板整帧视图。
     *
     * @param scenario 当前场景；null = 尚未选择（空态）。
     * @param triggeredByUser 是否带用户手势。
     * @param rows 按时机敏感度排序的计划行。
     * @param audit core 审计只读快照。
     * @param empty 无计划行（空态 / 异常态）。
     */
    data class View(
        val scenario: PlanScenario?,
        val triggeredByUser: Boolean,
        val rows: List<PlanRow>,
        val audit: PermAudit,
        val empty: Boolean,
    )

    private var scenario: PlanScenario? = null
    private var seeded: Map<PermKind, PermState> = emptyMap()

    /** 从串化快照播种历史态；坏串由 core `decode` 回落未问口径。 */
    fun seedEncoded(raw: String?): View {
        seeded = PermPersist.decode(raw)
        return snapshot()
    }

    /**
     * 按场景推导本轮申请计划；只组装，不申请。
     * @param scenario 历史画像场景。
     * @param triggeredByUser 是否由用户主动触发。
     * @param nowMs 评估时刻（毫秒，入参化，禁读系统钟）。
     */
    fun plan(scenario: PlanScenario, triggeredByUser: Boolean, nowMs: Long): View {
        this.scenario = scenario
        val rows = PermKind.entries.map { kind ->
            val state = seeded[kind] ?: defaultState(scenario)
            val timing = defaultTimingFor(kind)
            val decision = AskPolicy.decide(
                timing = timing,
                askedBefore = state != PermState.NOT_ASKED,
                granted = state == PermState.GRANTED,
                deniedOnce = state == PermState.DENIED_ONCE,
                deniedRepeated = state == PermState.DENIED_MULTIPLE ||
                    state == PermState.PERMANENTLY_DENIED,
                triggeredByUser = triggeredByUser,
            )

            recorder.noteState(kind, state)
            if (decision == AskDecision.PROMPT) {
                recorder.noteAsk(kind, nowMs)
            }
            if (decision == AskDecision.SETTINGS_SUGGEST) {
                recorder.noteSettingsGuide(kind)
            }

            PlanRow(
                kind = kind,
                timing = timing,
                decision = decision,
                state = state,
                reason = reasonOf(decision),
                denyNote = denyNote(kind, state),
            )
        }.sortedWith(compareBy({ timingOrdinal(it.timing) }, { it.kind.ordinal }))

        return snapshot(rows = rows, triggeredByUser = triggeredByUser)
    }

    /** 复位：场景与播种清空，审计回空基线（换新记录器，三张表回到 [PermAudit.Empty]）。 */
    fun reset(): View {
        scenario = null
        seeded = emptyMap()
        recorder = PermAuditRecorder()
        return snapshot()
    }

    /** 当前审计快照串化（core `encode` 口径，便于对账回读）。 */
    fun encodeAudit(): String = PermPersist.encode(recorder.snapshot().states)

    /** 当前面板视图只读快照。 */
    fun snapshot(rows: List<PlanRow> = emptyList(), triggeredByUser: Boolean = false): View = View(
        scenario = scenario,
        triggeredByUser = triggeredByUser,
        rows = rows,
        audit = recorder.snapshot(),
        empty = rows.isEmpty(),
    )

    private fun defaultState(scenario: PlanScenario): PermState = when (scenario) {
        PlanScenario.FRESH_INSTALL, PlanScenario.FIRST_USE -> PermState.NOT_ASKED
        PlanScenario.DENIED_ONCE -> PermState.DENIED_ONCE
        PlanScenario.DENIED_MULTIPLE -> PermState.DENIED_MULTIPLE
    }

    private fun reasonOf(decision: AskDecision): String = when (decision) {
        AskDecision.PROMPT -> "本轮可申请：时机到达且满足用户手势"
        AskDecision.SKIPPED_DENIED -> "曾被拒一次，非主动触发，本次不重复申请"
        AskDecision.SKIPPED_GRANTED -> "已授权，无需再申请"
        AskDecision.SKIPPED_NOT_REACHED -> "时机未到：待首次用到或用户主动操作时再评估"
        AskDecision.SETTINGS_SUGGEST -> "已多次被拒，不再直接申请，转设置页引导"
    }

    private fun denyNote(kind: PermKind, state: PermState): String? {
        val denyCount = when (state) {
            PermState.DENIED_ONCE -> 1
            PermState.DENIED_MULTIPLE, PermState.PERMANENTLY_DENIED -> 2
            else -> return null
        }
        val path = DenyPick.pick(kind, denyCount).path
        return DenyCopy.copy(kind, path)
    }

    private fun timingOrdinal(timing: AskTiming): Int = when (timing) {
        AskTiming.ON_PAGE_ENTER -> 1
        AskTiming.FIRST_USE -> 0
        AskTiming.ON_USER_ACTION -> 2
    }
}
