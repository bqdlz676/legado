package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.ArmyDef
import io.legado.app.ui.map.crossing.model.CampaignDefinition
import io.legado.app.ui.map.crossing.model.SideDef
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType

/**
 * 开局简报纯投影（GOTY-26「信息可读」）：从静态战役定义只读投影出一屏可读的开局简报。
 *
 * 为什么放 engine：简报只消费 model 层不可变数据，不接 Compose、不读控制器内部；
 * 与 [VictoryChecker] 同层，壳层首开战役时调一次取静态投影，回放 / 分支对比不经过这里。
 *
 * 纯函数约定：入参及其列表字段在 model 层均为 val，本投影不做任何回写；无时钟、无随机、
 * 不引平台类型。同一份定义两次调用，结果 data class 逐字相等。字段缺失不编数据：
 * 标量置 null，缺项进入 [CampaignBriefResult.missing]，壳层按标记留白，不补默认数字。
 */
object CampaignBrief {

    /** 一方阵营的开局简报。[name] 为 null 表示阵营名缺失，壳层按 sideId 兜底展示。 */
    data class SideBrief(
        val sideId: String,
        val name: String?,
        val initialStrength: Double,
        val armyCount: Int,
    )

    /** 一条胜利条件的结构化投影；[text] 为短句可读文案，缺失项在文案内显式标注。 */
    data class VictoryBrief(
        val type: VictoryType,
        val side: String?,
        val target: String?,
        val holdTurns: Int?,
        val hasPoint: Boolean,
        val op: String,
        val sub: List<VictoryBrief>,
        val text: String,
    )

    /** 地形与态势简报。[focusLabel] 为 null 表示焦点范围不可用；[weatherLabel] 为 null 表示无天候块。 */
    data class TerrainBrief(
        val focusLabel: String?,
        val ridgeCount: Int,
        val riverCount: Int,
        val weatherLabel: String?,
    )

    /**
     * 开局简报结果。[missing] 记录基线定义里缺失、本投影无法补全的条目名（如「标题」「阵营」），
     * 供壳层决定留白位置；缺项不参与数字合计。
     */
    data class CampaignBriefResult(
        val title: String?,
        val era: String?,
        val context: String?,
        val sides: List<SideBrief>,
        val victory: VictoryBrief?,
        val maxTurns: Int?,
        val terrain: TerrainBrief,
        val missing: List<String>,
    )

    /** 投影入口：只读 [def]，返回不可变简报。 */
    fun brief(def: CampaignDefinition): CampaignBriefResult {
        val missing = mutableListOf<String>()

        val title = def.title.ifBlank { null }
        if (title == null) missing += "标题"

        val era = def.era.ifBlank { null }
        if (era == null) missing += "年代"

        val context = def.context.ifBlank { null }

        val sides = projectSides(def.sides, def.armies)
        if (def.sides.isEmpty()) missing += "阵营"

        val victory = projectVictory(def.victory)

        val maxTurns = def.duration.takeIf { it >= 1 }
        if (maxTurns == null) missing += "回合上限"

        val terrain = projectTerrain(def)

        return CampaignBriefResult(
            title = title,
            era = era,
            context = context,
            sides = sides,
            victory = victory,
            maxTurns = maxTurns,
            terrain = terrain,
            missing = missing,
        )
    }

    private fun projectSides(sides: List<SideDef>, armies: List<ArmyDef>): List<SideBrief> {
        val bySide = armies.groupBy { it.sideId }
        val listed = sides.map { side ->
            val roster = bySide[side.id].orEmpty()
            SideBrief(
                sideId = side.id,
                name = side.name.ifBlank { null },
                initialStrength = roster.sumOf { it.strength },
                armyCount = roster.size,
            )
        }
        // 军队挂在未声明的 sideId 上：保留这伙军队并置 name=null，不把它并进别的阵营。
        val listedIds = sides.map { it.id }.toSet()
        val orphans = bySide.keys.filter { it !in listedIds }.map { id ->
            val roster = bySide[id].orEmpty()
            SideBrief(
                sideId = id,
                name = null,
                initialStrength = roster.sumOf { it.strength },
                armyCount = roster.size,
            )
        }
        return listed + orphans
    }

    private fun projectVictory(def: VictoryDef): VictoryBrief {
        val target = def.target?.ifBlank { null }
        val side = def.side?.ifBlank { null }
        val holdTurns = def.holdTurns.takeIf { it >= 1 }
        val sub = def.sub.map { projectVictory(it) }
        return VictoryBrief(
            type = def.type,
            side = side,
            target = target,
            holdTurns = holdTurns,
            hasPoint = def.point != null,
            op = def.op,
            sub = sub,
            text = victoryText(def.type, target, side, holdTurns, def.op, sub),
        )
    }

    private fun victoryText(
        type: VictoryType,
        target: String?,
        side: String?,
        holdTurns: Int?,
        op: String,
        sub: List<VictoryBrief>,
    ): String = when (type) {
        VictoryType.ANNIHILATE ->
            if (target != null) "歼灭「$target」" else "歼灭目标（目标未指定）"
        VictoryType.CAPTURE ->
            "占领据点并守住 ${holdTurns ?: "待定"} 回合"
        VictoryType.DEFEND ->
            if (side != null) "为 $side 守住据点直至回合耗尽" else "守住据点直至回合耗尽"
        VictoryType.ESCAPE ->
            if (target != null) "「$target」抵达逃脱点" else "目标抵达逃脱点（目标未指定）"
        VictoryType.REACH_POINT -> "军队抵达目标点"
        VictoryType.ROUT -> "击溃当面敌军，使其士气全溃"
        VictoryType.COMPOUND -> "组合条件（$op）：${sub.size} 项"
    }

    private fun projectTerrain(def: CampaignDefinition): TerrainBrief {
        val focus = def.focus
        val focusLabel = if (focus.radiusKm > 0.0) {
            "焦点 ${focus.center.lat}°, ${focus.center.lng}°；半径 ${focus.radiusKm} km"
        } else {
            null
        }
        val weather = def.weather
        val weatherLabel = if (weather != null) {
            "${weather.condition}；风 ${weather.windMps} m/s；${weather.temperatureC}°C"
        } else {
            null
        }
        return TerrainBrief(
            focusLabel = focusLabel,
            ridgeCount = def.terrain.ridges.size,
            riverCount = def.terrain.rivers.size,
            weatherLabel = weatherLabel,
        )
    }
}
