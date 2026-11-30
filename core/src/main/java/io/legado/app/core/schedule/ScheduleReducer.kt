package io.legado.app.core.schedule

import java.time.LocalDate

/**
 * 排班状态纯函数迁移器（归功能侧）：当前快照 + 动作 → 下一个快照。
 *
 * 为什么归 core：单元 / 记录的增删改与去重规则是零平台依赖的纯 JVM 规则，可在纯 JVM
 * 下单测；视觉侧 / 接入层只发动作、不改状态，规则全部收口在这里。
 *
 * 〔写法口径·勿回退〕同 [io.legado.app.core.campaign.EraTimelineContract]：object 实现
 * 接口时 Kotlin 不把接口内嵌套类型带进实现体作用域，实现体内一律用全限定名
 * [ScheduleContract.ScheduleState] / [ScheduleContract.ScheduleAction.X]，不裸写嵌套类型、
 * 不用 typealias 绕行（CI 实红先例见
 * `core/src/main/java/io/legado/app/core/host/ReadingHost.kt:68-71`）。
 */
object ScheduleReducer : ScheduleContract {

    fun reduce(
        state: ScheduleContract.ScheduleState,
        action: ScheduleContract.ScheduleAction,
    ): ScheduleContract.ScheduleState = when (action) {
        is ScheduleContract.ScheduleAction.AddUnit -> upsertUnit(state, action.unit)

        is ScheduleContract.ScheduleAction.UpdateUnit -> updateUnit(state, action.unit)

        is ScheduleContract.ScheduleAction.RemoveUnit -> removeUnit(state, action.id)

        is ScheduleContract.ScheduleAction.MarkDone -> markDone(state, action.unitId, action.date, action.completedAt)

        is ScheduleContract.ScheduleAction.MarkUndone -> markUndone(state, action.unitId, action.date)

        is ScheduleContract.ScheduleAction.Refresh ->
            ScheduleContract.ScheduleState(units = action.units, records = action.records)
    }

    /** 新增 / 同 id 替换（upsert）：同 id 旧单元被新单元整体覆盖，其完成记录保留至下次清洗。 */
    private fun upsertUnit(
        state: ScheduleContract.ScheduleState,
        unit: ScheduleContract.ScheduleUnit,
    ): ScheduleContract.ScheduleState {
        val replaced = state.units.map { if (it.id == unit.id) unit else it }
        val units = if (replaced.any { it.id == unit.id }) replaced else state.units + unit
        return state.copy(units = units)
    }

    /** 更新：id 找不到时原样返回（幂等），不凭空补单元。 */
    private fun updateUnit(
        state: ScheduleContract.ScheduleState,
        unit: ScheduleContract.ScheduleUnit,
    ): ScheduleContract.ScheduleState {
        if (state.units.none { it.id == unit.id }) return state
        return state.copy(units = state.units.map { if (it.id == unit.id) unit else it })
    }

    /** 删除单元：连带清除该单元全部完成记录，避免留下指向已删单元的孤儿回执。 */
    private fun removeUnit(
        state: ScheduleContract.ScheduleState,
        id: String,
    ): ScheduleContract.ScheduleState {
        if (state.units.none { it.id == id }) return state
        return state.copy(
            units = state.units.filterNot { it.id == id },
            records = state.records.filterNot { it.unitId == id },
        )
    }

    /**
     * 标记完成：只收录已存在单元的回执；同单元同日重复完成覆盖旧记录（去重键 = unitId + date），
     * 不堆叠多条同日回执。指向未知单元的动作不入库（脏记录由引擎解析侧归入忽略槽位）。
     */
    private fun markDone(
        state: ScheduleContract.ScheduleState,
        unitId: String,
        date: LocalDate,
        completedAt: Long,
    ): ScheduleContract.ScheduleState {
        if (state.units.none { it.id == unitId }) return state
        val kept = state.records.filterNot { it.unitId == unitId && it.date == date }
        return state.copy(
            records = kept + ScheduleContract.CompletionRecord(unitId, date, completedAt),
        )
    }

    /** 撤销某日完成：移除该单元该日记录；记录不存在时原样返回（幂等）。 */
    private fun markUndone(
        state: ScheduleContract.ScheduleState,
        unitId: String,
        date: LocalDate,
    ): ScheduleContract.ScheduleState = state.copy(
        records = state.records.filterNot { it.unitId == unitId && it.date == date },
    )
}
