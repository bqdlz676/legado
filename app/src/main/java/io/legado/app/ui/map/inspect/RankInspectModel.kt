package io.legado.app.ui.map.inspect

import io.legado.app.core.host.battlerank.BattlerankStage
import io.legado.app.core.host.battlerank.RankEntry
import io.legado.app.core.host.battlerank.RankedRow

/**
 * 战功榜面板 · 纯 JVM 视图模型。
 *
 * 职责边界：文案归一（计数文案 → Int）在模型层；加权分值（斩获 ×3.0 / 支援 ×1.0 / 存活 ×2.0）、
 * 同分破平次序、名次编号与 32 行截断规则单一源在 core [io.legado.app.core.host.battlerank.BattlerankHost]，
 * 本类不复制第二份。空批次 / 非法标识 / 负计数由 core 判 Empty / Failed，reason 原样上屏。
 */

/** 面板输入的一条原始战功记录（文案态；计数尚未归一）。 */
data class RankEntryInput(
    val id: String,
    val killsText: String,
    val assistsText: String,
    val survivedText: String,
)

/** 榜单一行展示态。 */
data class RankRowView(
    val rank: Int,
    val id: String,
    val score: Double,
    val kills: Int,
    val assists: Int,
    val survived: Int,
)

/** 战功榜面板视图态（不可变，外部只读）。 */
data class RankInspectView(
    /** 宿主收口态；模型尚未发起任何排序时为 null。 */
    val stage: BattlerankStage?,
    /** Empty / Failed 携带的可读原因；常规态为 null。 */
    val reason: String?,
    /** 当前展示行（截断后）。 */
    val rows: List<RankRowView>,
    /** 被截断的行数；未截断为 0。 */
    val clipped: Int,
    /** 全量行数；未截断与 rows 同长。 */
    val total: Int,
    val probes: Int,
    val misses: Int,
)

class RankInspectModel(
    private val bridge: RankInspectBridge,
) {

    /** 按文案记录发起一次排序；计数解析失败直接回 Failed 视图，不进 Host。 */
    fun rank(raw: List<RankEntryInput>): RankInspectView {
        val entries = mutableListOf<RankEntry>()
        raw.forEach { input ->
            val kills = input.killsText.trim().toIntOrNull()
            val assists = input.assistsText.trim().toIntOrNull()
            val survived = input.survivedText.trim().toIntOrNull()
            if (kills == null || assists == null || survived == null) {
                val label = input.id.trim().ifBlank { "未命名单位" }
                return failedView("战功计数无法解析：$label")
            }
            entries.add(RankEntry(id = input.id.trim(), kills = kills, assists = assists, survived = survived))
        }
        bridge.rank(entries)
        return snapshot()
    }

    private fun failedView(reason: String): RankInspectView {
        val stats = bridge.stats().snapshot()
        return RankInspectView(
            stage = null,
            reason = reason,
            rows = emptyList(),
            clipped = 0,
            total = 0,
            probes = stats.probes,
            misses = stats.misses,
        )
    }

    private fun snapshot(): RankInspectView {
        val state = bridge.state()
        val stats = bridge.stats().snapshot()
        return when (state) {
            is io.legado.app.core.host.battlerank.BattlerankState.Ready -> RankInspectView(
                stage = bridge.stage(),
                reason = null,
                rows = state.rows.map { rowView(it) },
                clipped = 0,
                total = state.rows.size,
                probes = stats.probes,
                misses = stats.misses,
            )
            is io.legado.app.core.host.battlerank.BattlerankState.Degraded -> RankInspectView(
                stage = bridge.stage(),
                reason = null,
                rows = state.rows.map { rowView(it) },
                clipped = state.clipped,
                total = state.total,
                probes = stats.probes,
                misses = stats.misses,
            )
            io.legado.app.core.host.battlerank.BattlerankState.Empty -> RankInspectView(
                stage = bridge.stage(),
                reason = "战功记录为空",
                rows = emptyList(),
                clipped = 0,
                total = 0,
                probes = stats.probes,
                misses = stats.misses,
            )
            is io.legado.app.core.host.battlerank.BattlerankState.Failed -> RankInspectView(
                stage = bridge.stage(),
                reason = state.reason,
                rows = emptyList(),
                clipped = 0,
                total = 0,
                probes = stats.probes,
                misses = stats.misses,
            )
        }
    }

    private fun rowView(row: RankedRow) = RankRowView(
        rank = row.rank,
        id = row.id,
        score = row.score,
        kills = row.kills,
        assists = row.assists,
        survived = row.survived,
    )

    companion object {
        /** 面板首屏示例记录（仅展示用种子；规则口径仍以 core 为准）。 */
        fun sample(): List<RankEntryInput> = listOf(
            RankEntryInput("斥候甲", "3", "1", "1"),
            RankEntryInput("步卒乙", "1", "4", "2"),
            RankEntryInput("骑兵丙", "2", "0", "0"),
            RankEntryInput("弩手丁", "0", "2", "3"),
        )
    }
}
