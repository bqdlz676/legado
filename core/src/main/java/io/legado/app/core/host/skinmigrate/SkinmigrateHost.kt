package io.legado.app.core.host.skinmigrate

import io.legado.app.core.host.skinmigrate.MigrateEvent
import io.legado.app.core.host.skinmigrate.MigrateMark
import io.legado.app.core.host.skinmigrate.MigrateStage
import io.legado.app.core.host.skinmigrate.MigrateState
import io.legado.app.core.host.skinmigrate.MigrateToken
import io.legado.app.core.host.skinmigrate.PendingItem
import io.legado.app.core.host.skinmigrate.SkinmigrateStats

/**
 * 旧皮肤迁移状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，键位映射、
 * 冲突保留与待确认登记收口在本类，接线侧只能发事件不能就地改状态；适用条件：
 * 不取系统时钟、不依赖平台类型，时间一律走 nowMs 入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 已知旧键（含中英别名）迁入新令牌表。
 * - ② 无对应令牌的旧键进入待确认列表，原因记 UNKNOWN。
 * - ③ 与表内旧值冲突时保留旧值，提议色登记待确认，原因记 CONFLICT。
 * - ④ 待确认项携带旧键名、旧表色值与登记原因。
 * - ⑤ 人工确认后按键名摘除待确认项。
 * - ⑥ 四态 Ready / Degraded（出现过冲突或未知键）/ Empty（尚无迁移）/ Failed。
 */
class SkinmigrateHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 旧键到新令牌的别名表。 */
        val KEY_ALIASES: Map<String, MigrateToken> = mapOf(
            "paper" to MigrateToken.PAPER,
            "纸" to MigrateToken.PAPER,
            "ink" to MigrateToken.INK,
            "墨" to MigrateToken.INK,
            "gold" to MigrateToken.GOLD,
            "金" to MigrateToken.GOLD,
            "vermilion" to MigrateToken.VERMILION,
            "朱" to MigrateToken.VERMILION,
        )

        /** 冲突登记原因。 */
        const val REASON_CONFLICT = "CONFLICT"

        /** 未知键登记原因。 */
        const val REASON_UNKNOWN = "UNKNOWN"
    }

    /** 当前迁移快照（不可变，外部只读）。 */
    var state: MigrateState = MigrateState(table = emptyMap(), pending = emptyList(), migrated = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: MigrateStage = MigrateStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MigrateMark = MigrateMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SkinmigrateStats = SkinmigrateStats.Empty
        private set

    /** 迁移落地的新令牌表。 */
    private var table: Map<MigrateToken, Int> = emptyMap()

    /** 待人工确认项序列。 */
    private var pending: List<PendingItem> = emptyList()

    /** 降级置位：冲突或未知键出现过即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: MigrateEvent): MigrateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MigrateEvent.Import -> onImport(event.legacy)
            is MigrateEvent.Confirm -> onConfirm(event.key)
            is MigrateEvent.Reset -> onReset()
        }
    }

    private fun onImport(legacy: Map<String, Int>): MigrateState {
        if (stage == MigrateStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        var imported = 0
        for ((key, color) in legacy) {
            if (color !in 0..COLOR_MASK) {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                continue
            }
            val token = KEY_ALIASES[key]
            if (token == null) {
                pending = pending + PendingItem(key = key, legacyColor = color, reason = REASON_UNKNOWN)
                degraded = true
                lastMark = MigrateMark.UNKNOWN
                stats = stats.copy(unknownCount = stats.unknownCount + 1)
                continue
            }
            val existing = table[token]
            if (existing != null && existing != color) {
                pending = pending + PendingItem(key = key, legacyColor = color, reason = REASON_CONFLICT)
                degraded = true
                lastMark = MigrateMark.CONFLICT
                stats = stats.copy(conflictCount = stats.conflictCount + 1)
                continue
            }
            table = table + (token to color)
            imported += 1
            stats = stats.copy(migratedCount = stats.migratedCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onConfirm(key: String): MigrateState {
        if (stage == MigrateStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        pending = pending.filterNot { it.key == key }
        lastMark = MigrateMark.PLAIN
        refreshStage()
        return publish()
    }

    private fun onReset(): MigrateState {
        table = emptyMap()
        pending = emptyList()
        degraded = false
        stage = MigrateStage.Empty
        reason = ""
        lastMark = MigrateMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == MigrateStage.Failed) {
            return
        }
        stage = when {
            table.isEmpty() && pending.isEmpty() -> MigrateStage.Empty
            degraded -> MigrateStage.Degraded
            else -> MigrateStage.Ready
        }
    }

    private fun reject(message: String): MigrateState {
        reason = message
        lastMark = MigrateMark.REJECTED
        refreshStage()
        return publish()
    }

    private fun publish(): MigrateState {
        state = MigrateState(table = table, pending = pending, migrated = table.size)
        return state
    }
}
