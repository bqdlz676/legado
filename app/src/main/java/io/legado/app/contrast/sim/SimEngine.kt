package io.legado.app.contrast.sim

import kotlin.math.abs
import kotlin.math.floor

/**
 * 推演主引擎（ENG-001~033）：吃 CampaignSpec + TerrainGrid，吐回合史。
 * 引擎不内置任何一场战役（ENG-002）：换仗只换 JSON，不换代码。
 * 每回合流程：① 事件 if-trigger → ② 意图决策 → ③ 沿 A* 移动 → ④ 遭遇战 → ⑤ 状态更新（疲劳/士气/断粮/溃散）→ ⑥ 胜利判定（每回合都查，ENG-022）
 * 自动模式 [autoRun] 跑到底；手动模式 [step] 可带意图覆盖（ENG-024）；[snapshot]/[restore] 做分支存档（ENG-025）。
 */
class SimEngine(
    val campaign: CampaignSpec,
    val grid: TerrainGrid,
) {
    data class TurnLog(val turn: Int, val entries: List<String>, val armies: List<ArmyState>)

    data class SimResult(val winnerSide: String?, val draw: Boolean, val verdict: String, val turns: List<TurnLog>)

    private val armies = campaign.armies.map { s ->
        ArmyState(
            id = s.id, name = s.name, side = s.side, type = s.type,
            x = s.posX, y = s.posY, strength = s.strength, fatigue = s.fatigue,
            morale = s.morale, intent = s.intent, targetX = s.posX, targetY = s.posY,
        )
    }.toMutableList()

    val armiesView: List<ArmyState> get() = armies

    var turn = 0
        private set
    var winnerSide: String? = null
        private set
    var draw = false
        private set
    var verdict = ""
        private set

    private val eventsFired = BooleanArray(campaign.events.size)
    private val captureTurns = HashMap<String, Int>()
    private val history = ArrayList<TurnLog>()
    val turns: List<TurnLog> get() = history

    init {
        // 开局目标：ADVANCE 指向最近敌军；其余保持原地（CONTINUE 语义由规则 10 接管）
        for (a in armies) {
            if (a.intent == "ADVANCE") {
                val e = IntentResolver.enemiesOf(a, armies).minByOrNull { IntentResolver.manhattan(a, it) }
                if (e != null) { a.targetX = e.x; a.targetY = e.y }
            }
        }
    }

    fun isFinished(): Boolean = winnerSide != null || draw || turn >= campaign.duration

    /** 自动推演（ENG-023）：一直跑到分出胜负或回合用尽。 */
    fun autoRun(): SimResult {
        var guard = 0
        while (!isFinished() && guard++ < campaign.duration + 1) step()
        return result()
    }

    fun result(): SimResult = SimResult(winnerSide, draw && winnerSide == null, verdict, history.toList())

    /** 手动改意图后的状态存档（ENG-025）：只存可变量，不存引擎外壳。 */
    data class Snapshot(val turn: Int, val armies: List<ArmyState>, val fired: List<Boolean>, val captures: Map<String, Int>)

    fun snapshot(): Snapshot = Snapshot(turn, armies.map { it.copyState() }, eventsFired.toList(), HashMap(captureTurns))

    fun restore(s: Snapshot) {
        turn = s.turn
        winnerSide = null
        draw = false
        verdict = ""
        for (i in armies.indices) {
            val src = s.armies.getOrNull(i) ?: continue
            val dst = armies[i]
            dst.x = src.x; dst.y = src.y; dst.strength = src.strength; dst.fatigue = src.fatigue
            dst.morale = src.morale; dst.intent = src.intent; dst.targetX = src.targetX; dst.targetY = src.targetY
            dst.eliminated = src.eliminated; dst.surrendered = src.surrendered
            dst.supplyCutTurns = src.supplyCutTurns; dst.inCombat = src.inCombat; dst.ambushSpent = src.ambushSpent
        }
        for (i in eventsFired.indices) eventsFired[i] = s.fired.getOrElse(i) { false }
        captureTurns.clear(); captureTurns.putAll(s.captures)
        while (history.size > turn) history.removeAt(history.size - 1)
    }

    /**
     * 推进一回合。[overrides] 是手动模式下的意图覆盖（armyId → 意图名，如 "BREAKOUT"/"HOLD"）。
     * 已结束（分出胜负/回合用尽）时再调直接返回当前回合的空日志，不抛（GL-039）。
     */
    fun step(overrides: Map<String, String> = emptyMap()): TurnLog {
        if (isFinished()) return TurnLog(turn, listOf("推演已结束（$verdict）"), armies.map { it.copyState() })
        turn++
        val entries = ArrayList<String>()

        // ① 事件 if-trigger
        applyEvents(turn, entries)

        for (a in armies) a.inCombat = false

        // ② 意图决策 + ③ 移动（逐个结算；先动先占地，后动看到的是新位置）
        for (a in armies) {
            if (!a.alive) continue
            val override = overrides[a.id]
            val decision = if (override != null) {
                val target = targetFor(a, override)
                IntentResolver.Decision(override, target.first, target.second)
            } else {
                IntentResolver.resolve(a, armies, grid, supplyPointOf(a.side))
            }
            a.intent = decision.intent
            a.targetX = decision.targetX
            a.targetY = decision.targetY
            if (decision.intent == "HOLD" || decision.intent == "AMBUSH") continue

            val path = Pathfinder.find(grid, a.x, a.y, a.targetX, a.targetY, a.type)
            if (path.isEmpty()) continue
            val speed = baseSpeed(a.type) * MoraleSystem.speedMult(a.fatigue)
            val steps = minOf(path.size, floor(speed.toDouble()).toInt())
            if (steps <= 0) continue
            for (k in 0 until steps) { a.x = path[k].first; a.y = path[k].second }
            entries += "${a.name} ${decision.intent} 行军 $steps 格 → (${a.x},${a.y})"
            MoraleSystem.afterMovement(a, steps)
        }

        // ④ 遭遇检测：异方相邻（四邻）即战；每对只结算一次
        val seen = HashSet<String>()
        val aliveNow = armies.filter { it.alive }
        for (a in aliveNow) {
            for (b in aliveNow) {
                if (a.side == b.side) continue
                // 相邻（曼哈顿 1）或同格（行军目标就是敌军所在格，走到贴脸=0）都触发遭遇
                if (IntentResolver.manhattan(a, b) > 1) continue
                val key = if (a.id < b.id) "${a.id}|${b.id}" else "${b.id}|${a.id}"
                if (!seen.add(key)) continue
                if (!a.alive || !b.alive) continue
                a.inCombat = true; b.inCombat = true
                val ambush = a.intent == "AMBUSH" && !a.ambushSpent
                if (ambush) a.ambushSpent = true
                val res = CombatResolver.resolve(a, b, grid, ambushedByAttacker = ambush)
                entries += res.log
                res.loser.let { l ->
                    val w = res.winner
                    if (CombatResolver.retreatOneCell(l, w, grid)) entries += "${l.name} 后撤至 (${l.x},${l.y})"
                    if (l.strength <= 0.5f) { l.eliminated = true; entries += "${l.name} 兵力耗尽，全军覆没" }
                }
            }
        }

        // ⑤ 断粮计数 + 回合末溃散
        //    「补给断绝」= 己方补给点被敌军贴住（距离 ≤1，粮道被掐），不是"离补给点远"。
        //    为什么改口径：垓下汉军从四个方向合围，北路汉军距南侧补给点 38 格，按距离算开局即断粮，
        //    第 5 回合起全部掉头 RETREAT 回补给点，合围永远收不拢（四面楚歌永远等不到项羽出局）。
        for (a in armies) {
            if (!a.alive) continue
            val sp = supplyPointOf(a.side)
            if (sp != null) {
                val cut = armies.any { it.alive && it.side != a.side && abs(it.x - sp.first) + abs(it.y - sp.second) <= 1 }
                if (cut) a.supplyCutTurns++ else a.supplyCutTurns = 0
                if (a.supplyCutTurns > 3) entries += "${a.name} 断粮 ${a.supplyCutTurns} 回合"
            }
        }
        for (a in armies) {
            if (a.alive && a.morale == "broken") {
                a.eliminated = true
                entries += "${a.name} 士气崩溃，军队解散"
            }
        }

        // ⑥ 胜利判定（每回合都查）
        val win = checkVictory()
        if (win != null) {
            winnerSide = win.first
            verdict = win.second
            entries += "胜负已分：${win.second}"
        } else if (turn >= campaign.duration) {
            draw = true
            verdict = "到达 ${campaign.duration} 回合上限，未分胜负"
            entries += verdict
        }

        val log = TurnLog(turn, entries, armies.map { it.copyState() })
        history.add(log)
        return log
    }

    // ───────────────────────── 事件 ─────────────────────────

    private fun applyEvents(t: Int, entries: MutableList<String>) {
        for ((i, ev) in campaign.events.withIndex()) {
            if (eventsFired[i]) continue
            val tr = ev.trigger
            if (tr.turn != null && tr.turn != t) continue
            val arm = tr.army?.let { id -> armies.firstOrNull { it.id == id } }
            if (tr.army != null && (arm == null || !arm.alive)) continue
            if (tr.strengthBelow != null && (arm == null || arm.strength >= tr.strengthBelow)) continue
            eventsFired[i] = true
            val ac = ev.action
            val target = ac.target?.let { id -> armies.firstOrNull { it.id == id } } ?: arm
            val reason = ac.reason ?: ac.type
            when (ac.type) {
                "moraleChange" -> {
                    val v = ac.value ?: "wavering"
                    if (target != null && target.alive) {
                        target.morale = v
                        entries += "第${t}回合｜${reason}：${target.name} 士气 → $v"
                    }
                }
                "surrender" -> if (target != null && target.alive) {
                    target.surrendered = true
                    entries += "第${t}回合｜${reason}：${target.name} 投降"
                }
                "strengthChange" -> if (target != null) {
                    target.strength = (target.strength + (ac.value?.toFloatOrNull() ?: 0f)).coerceAtLeast(0f)
                }
                else -> entries += "第${t}回合｜未知事件 ${ac.type}（已忽略）"
            }
        }
    }

    // ───────────────────────── 胜利判定（ENG-021） ─────────────────────────

    private fun checkVictory(): Pair<String, String>? {
        val v = campaign.victory
        if (!evalVictory(v)) return null
        val side = v.side ?: ""
        return side to "胜利条件 ${v.type} 达成（胜方：$side）"
    }

    private fun evalVictory(spec: VictorySpec): Boolean {
        when (spec.type) {
            "annihilate" -> {
                val t = spec.target?.let { id -> armies.firstOrNull { it.id == id } }
                return if (t != null) !t.alive
                else spec.side != null && armies.none { it.side != spec.side && it.alive }
            }
            "rout" -> {
                val side = spec.side ?: return false
                val foes = armies.filter { it.side != side }
                val mine = armies.filter { it.side == side }
                return foes.isNotEmpty() && mine.any { it.alive } &&
                    foes.all { !it.alive || it.morale == "broken" }
            }
            "reachPoint" -> {
                val p = parsePoint(spec.target) ?: return false
                return armies.any { it.alive && (spec.side == null || it.side == spec.side) && it.x == p.first && it.y == p.second }
            }
            "escape" -> {
                // target 给逃脱点 "x,y"，unit 给要逃脱的军队 id（两个字段各管一职）
                val p = parsePoint(spec.target) ?: return false
                val t = spec.unit?.let { id -> armies.firstOrNull { it.id == id } } ?: return false
                return t.alive && t.x == p.first && t.y == p.second
            }
            "defend" -> {
                val p = parsePoint(spec.target) ?: return false
                val side = spec.side ?: return false
                if (turn < campaign.duration) return false
                return armies.none { it.alive && it.side != side && abs(it.x - p.first) + abs(it.y - p.second) <= 1 }
            }
            "capture" -> {
                val p = parsePoint(spec.target) ?: return false
                val side = spec.side ?: return false
                val holding = armies.any { it.alive && it.side == side && it.x == p.first && it.y == p.second }
                val key = "$side@${p.first},${p.second}"
                val n = if (holding) (captureTurns[key] ?: 0) + 1 else 0
                captureTurns[key] = n
                return n >= 3
            }
            "compound" -> {
                return if (spec.op == "or") spec.of.any { evalVictory(it) } else spec.of.all { evalVictory(it) }
            }
            else -> return false
        }
    }

    // ───────────────────────── 杂项 ─────────────────────────

    private fun supplyPointOf(side: String): Pair<Int, Int>? {
        val sp = campaign.supply[side] ?: return null
        if (sp.size < 2) return null
        return sp[0] to sp[1]
    }

    private fun parsePoint(s: String?): Pair<Int, Int>? {
        val parts = s?.split(",") ?: return null
        if (parts.size != 2) return null
        val x = parts[0].trim().toIntOrNull() ?: return null
        val y = parts[1].trim().toIntOrNull() ?: return null
        return x to y
    }

    private fun baseSpeed(type: String): Double = when (type) {
        "cavalry" -> 6.0
        "elite" -> 5.0
        "militia" -> 3.0
        else -> 4.0
    }

    /** 手动改意图时的目标点：按意图名取合理目标（不指向自己脚下以外的空目标）。 */
    private fun targetFor(a: ArmyState, intent: String): Pair<Int, Int> {
        val enemies = IntentResolver.enemiesOf(a, armies)
        return when (intent) {
            "HOLD", "AMBUSH" -> a.x to a.y
            "RETREAT" -> supplyPointOf(a.side) ?: (a.x to a.y)
            "FIGHT", "ADVANCE" -> enemies.minByOrNull { IntentResolver.manhattan(a, it) }?.let { it.x to it.y } ?: (a.x to a.y)
            "BREAKOUT" -> enemies.minByOrNull { it.strength }?.let { it.x to it.y } ?: (a.x to a.y)
            "ROUT" -> {
                val last = grid.size - 1
                listOf(0 to 0, last to 0, 0 to last, last to last).maxByOrNull { c ->
                    enemies.minOfOrNull { abs(c.first - it.x) + abs(c.second - it.y) } ?: 0
                } ?: (a.x to a.y)
            }
            "SUPPORT" -> armies.firstOrNull { it.alive && it.side == a.side && it.id != a.id && it.inCombat }?.let { it.x to it.y } ?: (a.x to a.y)
            "SEIZE" -> grid.chokePoints.minByOrNull { idx ->
                abs(idx % grid.size - a.x) + abs(idx / grid.size - a.y)
            }?.let { (it % grid.size) to (it / grid.size) } ?: (a.x to a.y)
            else -> a.targetX to a.targetY
        }
    }

}