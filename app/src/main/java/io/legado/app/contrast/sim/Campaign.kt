package io.legado.app.contrast.sim

/** 战役焦点区（ENG-003）：地图中心经纬 + 半径（km）。 */
data class TerrainFocus(val centerLng: Double, val centerLat: Double, val radiusKm: Int)

/**
 * 胜利条件（ENG-021）：annihilate|capture|defend|escape|reachPoint|rout|compound。
 * compound 用 op=and|or + of 子条件递归；target 对 reachPoint/capture/defend 是 "x,y" 格坐标。
 */
data class VictorySpec(
    val type: String,
    val side: String? = null,
    /** 对 annihilate 是军队 id；对 reachPoint/capture/defend 是 "x,y" 格坐标；对 escape 是逃脱点 "x,y"。 */
    val target: String? = null,
    /** 对 escape 是被要求逃脱的军队 id（target 给坐标时两个字段各管一职）。 */
    val unit: String? = null,
    val op: String? = null,
    val of: List<VictorySpec> = emptyList(),
)

/** 初始军队（ENG-004）：strength 是相对战斗力，不搞人数。 */
data class ArmySpec(
    val id: String,
    val name: String,
    val side: String,
    val color: String,
    val posX: Int,
    val posY: Int,
    val strength: Float,
    val type: String,
    val fatigue: Float,
    val morale: String,
    val intent: String,
)

/** 事件触发条件（ENG-005/006：声明式 if-trigger，不是硬编码"第 5 回合发生"）。 */
data class EventTrigger(
    val turn: Int? = null,
    val army: String? = null,
    val strengthBelow: Float? = null,
)

/** 事件动作：moraleChange / surrender / strengthChange。 */
data class EventAction(
    val type: String,
    val target: String? = null,
    val value: String? = null,
    val reason: String? = null,
)

data class ScriptEvent(val trigger: EventTrigger, val action: EventAction)

/** 一场战役 = 一份 JSON（ENG-002/003）。supply 是各方补给点 "x,y"（断粮判定用，可缺省）。 */
data class CampaignSpec(
    val id: String,
    val title: String,
    val era: String,
    val terrainFocus: TerrainFocus,
    val heightMap: String,
    val duration: Int,
    val victory: VictorySpec,
    val armies: List<ArmySpec>,
    val events: List<ScriptEvent>,
    val supply: Map<String, List<Int>>,
)

/**
 * 战场上的军队状态（ENG-004/ENG-019）。可变字段：引擎逐回合推进时原地改，省去每回合重建。
 * 外部看回合史时用 [copyState] 拿独立快照，避免历史被后续回合改脏。
 */
data class ArmyState(
    val id: String,
    val name: String,
    val side: String,
    val type: String,
    var x: Int,
    var y: Int,
    var strength: Float,
    var fatigue: Float,
    var morale: String,
    var intent: String,
    var targetX: Int,
    var targetY: Int,
    var eliminated: Boolean = false,
    var surrendered: Boolean = false,
    var supplyCutTurns: Int = 0,
    /** 本回合是否处于遭遇战（被攻击/相邻敌军）——意图优先级第 1 条。 */
    var inCombat: Boolean = false,
    /** 伏击是否已打出去（打出去后不再算伏击加成）。 */
    var ambushSpent: Boolean = false,
    /** 情报模糊（ENG-015）：视野外敌军用上次已知位置。 */
    var lastKnownX: Int = x,
    var lastKnownY: Int = y,
) {
    fun copyState(): ArmyState = copy()
    val alive: Boolean get() = !eliminated && !surrendered
}

object CampaignParser {

    /** 解析战役 JSON；缺字段一律给安全默认值，不抛（GL-039）。只有 JSON 语法错才由 Json 抛。 */
    fun parse(text: String): CampaignSpec {
        val root = Json.obj(Json.parse(text))
        val focus = Json.obj(root["terrainFocus"])
        val center = Json.arr(focus["center"])
        val armies = Json.arr(root["armies"]).map { a ->
            val o = Json.obj(a)
            val pos = Json.arr(o["initialPos"])
            ArmySpec(
                id = Json.str(o["id"]),
                name = Json.str(o["name"]),
                side = Json.str(o["side"]),
                color = Json.str(o["color"], "#1A1410"),
                posX = Json.int(pos.getOrNull(0)),
                posY = Json.int(pos.getOrNull(1)),
                strength = Json.num(o["strength"], 1.0).toFloat(),
                type = Json.str(o["type"], "regular"),
                fatigue = Json.num(o["fatigue"], 0.0).toFloat(),
                morale = Json.str(o["morale"], "steady"),
                intent = Json.str(o["intent"], "HOLD"),
            )
        }
        val events = Json.arr(root["events"]).map { e ->
            val eo = Json.obj(e)
            val tr = Json.obj(eo["trigger"])
            val ac = Json.obj(eo["action"])
            ScriptEvent(
                trigger = EventTrigger(
                    turn = if (tr.containsKey("turn")) Json.int(tr["turn"]) else null,
                    army = tr["army"] as? String,
                    strengthBelow = if (tr.containsKey("strengthBelow")) Json.num(tr["strengthBelow"]).toFloat() else null,
                ),
                action = EventAction(
                    type = Json.str(ac["type"]),
                    target = ac["target"] as? String,
                    value = ac["value"]?.toString(),
                    reason = ac["reason"] as? String,
                ),
            )
        }
        val supply = Json.obj(root["supply"]).mapValues { (_, v) -> Json.arr(v).map { Json.int(it) } }
        return CampaignSpec(
            id = Json.str(root["id"]),
            title = Json.str(root["title"]),
            era = Json.str(root["era"]),
            terrainFocus = TerrainFocus(
                centerLng = Json.num(center.getOrNull(0)),
                centerLat = Json.num(center.getOrNull(1)),
                radiusKm = Json.int(focus["radius"], 80),
            ),
            heightMap = Json.str(root["heightMap"]),
            duration = Json.int(root["duration"], 30),
            victory = parseVictory(Json.obj(root["victory"])),
            armies = armies,
            events = events,
            supply = supply,
        )
    }

    private fun parseVictory(o: Map<String, Any?>): VictorySpec = VictorySpec(
        type = Json.str(o["type"]),
        side = o["side"] as? String,
        target = o["target"] as? String,
        unit = o["unit"] as? String,
        op = o["op"] as? String,
        of = Json.arr(o["of"]).map { parseVictory(Json.obj(it)) },
    )
}