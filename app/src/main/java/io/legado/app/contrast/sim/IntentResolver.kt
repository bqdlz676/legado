package io.legado.app.contrast.sim

import kotlin.math.abs

/**
 * 规则意图轮询（ENG-016/020/030/031/032）：七级优先级自上而下，先硬性生存条件，再战术机会，最后维持。
 * 纯函数：不持有状态、不读随机、不联网（ENG-033 一回合 <1ms 的上限来自这里零分配大结构）。
 * 规则顺序（ENG-032 规则表，硬性生存条件前置）：
 *  1 士气 broken → ROUT 远离所有敌
 *  2 被围（三面及以上有敌）→ BREAKOUT 朝最弱敌
 *  3 断粮 >3 回合 → RETREAT 朝补给点
 *  4 相邻有敌/正在遭遇 → FIGHT 最近敌
 *  5 关隘 + 敌距<5 + 未暴露 → AMBUSH 原地
 *  6 持制高点 + 敌距<3 → HOLD 防御
 *  7 兵力 3× 于最近敌 → ADVANCE
 *  8 盟友相邻被攻击 → SUPPORT
 *  9 未持关隘 + 敌距>5 + 关隘空 → SEIZE 最近关隘
 * 10 以上均不触发 + 当前有意图 → CONTINUE
 * 11 以上均不触发 + 无意图 → HOLD
 */
object IntentResolver {

    data class Decision(val intent: String, val targetX: Int, val targetY: Int)

    fun manhattan(a: ArmyState, b: ArmyState): Int = abs(a.x - b.x) + abs(a.y - b.y)

    fun enemiesOf(a: ArmyState, all: List<ArmyState>): List<ArmyState> =
        all.filter { it.alive && it.side != a.side }

    fun resolve(
        a: ArmyState,
        all: List<ArmyState>,
        grid: TerrainGrid,
        supplyPoint: Pair<Int, Int>? = null,
    ): Decision {
        val enemies = enemiesOf(a, all)
        val near = enemies.minByOrNull { manhattan(a, it) } ?: return Decision("HOLD", a.x, a.y)
        val dNear = manhattan(a, near)

        // 1 士气 broken：溃逃（硬性生存条件最优先），朝离所有敌军最远的一角
        if (a.morale == "broken") {
            val c = farCorner(a, enemies, grid)
            return Decision("ROUT", c.first, c.second)
        }

        // 2 被围（三面及以上相邻格有敌）：朝最弱敌突围。
        //   为什么排在 FIGHT 前面：三面以上相邻时 dNear 必 ≤1，FIGHT 若在前这条永远走不到（死代码）；
        //   且硬性生存处置应压过普通遭遇应战，与 ENG-032「先查硬性生存条件」一致。
        val adjacent = countAdjacentEnemies(a, enemies)
        if (adjacent >= 3) {
            val weakest = enemies.minByOrNull { it.strength }!!
            return Decision("BREAKOUT", weakest.x, weakest.y)
        }

        // 3 断粮超过 3 回合：退向最近补给点（硬性生存条件，先于应战）
        if (a.supplyCutTurns > 3 && supplyPoint != null) {
            return Decision("RETREAT", supplyPoint.first, supplyPoint.second)
        }

        // 4 遭遇战 / 相邻敌军：应战
        if (a.inCombat || dNear <= 1) return Decision("FIGHT", near.x, near.y)

        // 5 伏击条件：站在关隘、敌距 <5、尚未暴露
        if (grid.isChoke(a.x, a.y) && dNear < 5 && !a.ambushSpent) {
            return Decision("AMBUSH", a.x, a.y)
        }

        // 6 制高点防御：占高地且敌近
        if (grid.highGround(a.x, a.y, 2) && dNear < 3) {
            return Decision("HOLD", a.x, a.y)
        }

        // 7 兵力 3 倍于最近敌：进军
        if (a.strength >= 3f * near.strength) {
            return Decision("ADVANCE", near.x, near.y)
        }

        // 8 盟友相邻被攻击：支援
        val ally = all.firstOrNull { it.alive && it.side == a.side && it.id != a.id && it.inCombat && manhattan(a, it) <= 2 }
        if (ally != null) return Decision("SUPPORT", ally.x, ally.y)

        // 9 敌尚远、关隘空着：抢占最近关隘（地图没有关隘时跳过，不空跑）
        if (!grid.isChoke(a.x, a.y) && dNear > 5) {
            val choke = nearestChoke(grid, a.x, a.y)
            if (choke != null) return Decision("SEIZE", choke.first, choke.second)
        }

        // 10 当前有意图（且目标不是自己脚下）：继续执行
        if (a.intent != "HOLD" && a.intent != "FIGHT" && (a.targetX != a.x || a.targetY != a.y)) {
            return Decision(a.intent, a.targetX, a.targetY)
        }

        // 11 无意图：据守
        return Decision("HOLD", a.x, a.y)
    }

    private fun countAdjacentEnemies(a: ArmyState, enemies: List<ArmyState>): Int {
        var c = 0
        for (e in enemies) {
            val d = manhattan(a, e)
            if (d == 1 || (abs(a.x - e.x) == 1 && abs(a.y - e.y) == 1)) c++
        }
        return c
    }

    /** 离所有敌军"总距离最大"的四个角，用于溃逃方向（不跑进河里：角若不可入改用中心反向点）。 */
    private fun farCorner(a: ArmyState, enemies: List<ArmyState>, grid: TerrainGrid): Pair<Int, Int> {
        val last = grid.size - 1
        val corners = listOf(0 to 0, last to 0, 0 to last, last to last)
        var best = corners[0]
        var bestScore = -1
        for (c in corners) {
            // 角可能落在河道/边界上：向内收一格，直到可站
            var p = c
            var guard = 0
            while (grid.isRiver(p.first, p.second) && guard++ < 4) {
                p = p.first.coerceIn(1, last - 1) to p.second.coerceIn(1, last - 1)
                if (!grid.isRiver(p.first, p.second)) break
                p = (if (p.first == 1) 2 else last - 1) to p.second
            }
            val score = enemies.sumOf { abs(p.first - it.x) + abs(p.second - it.y) }
            if (score > bestScore) { bestScore = score; best = p }
        }
        return best
    }

    private fun nearestChoke(grid: TerrainGrid, x: Int, y: Int): Pair<Int, Int>? {
        if (grid.chokePoints.isEmpty()) return null
        var best: Pair<Int, Int>? = null
        var bestD = Int.MAX_VALUE
        for (idx in grid.chokePoints) {
            val cx = idx % grid.size; val cy = idx / grid.size
            val d = abs(cx - x) + abs(cy - y)
            if (d < bestD) { bestD = d; best = cx to cy }
        }
        return best
    }
}