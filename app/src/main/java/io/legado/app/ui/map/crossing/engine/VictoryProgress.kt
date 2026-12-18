package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.Corps
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.model.VictoryDef
import io.legado.app.ui.map.crossing.model.VictoryType
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 胜利进度投影（纯 JVM，只读）。
 *
 * 缺口审计：[VictoryChecker] 只在条件达成 / 回合耗尽时给出终局裁决，场上看不到「离胜利还有多远」。
 * 本对象按同一事实口径把每条胜利条件折算成确定性的达标布尔与 0..100 进度，供壳层画进度条 / 占点
 * 刻度。它不做终局裁决：胜负档位、胜者归属仍由 [VictoryChecker] 判定，本层只透传快照里的终局字段。
 *
 * 纯函数 / 只读约定：不修改传入的 [corps] 列表、captureHoldTurns / pointHolders 表与
 * alliedSideIds 集合（仅持引用读取）；无时钟、无随机、无 Android 依赖。空表 / 缺字段一律回落 0，
 * 不抛 NPE；进度百分比钳制在 0..100，越界事实不产生负值或超百。
 *
 * 口径对齐：据点 key 格式、抵达半径、友方谓词均复用 [VictoryChecker] 同一口径；checker 私有
 * 不可复用的部分（据点 key 拼装）在此逐字复刻，若 checker 改 key 格式 / 半径，两处须同改。
 */
object VictoryProgress {

    /**
     * 单条胜利条件的进度投影；[met] 为事实阈值是否达成，不含胜负裁决文案。
     * [children] 仅 COMPOUND 条件携带展开后的子进度，其余条件为 null。
     */
    data class ConditionProgress(
        val type: VictoryType,
        val met: Boolean,
        val percent: Int,
        val detail: String,
        val children: List<ConditionProgress>? = null,
    )

    /** 一场战役的整体进度投影。终局字段来自快照透传，不在本层重算。 */
    data class ProgressProjection(
        val status: BattleStatus,
        val winnerSide: String?,
        val turn: Int,
        val duration: Int,
        val conditions: List<ConditionProgress>,
        val overallPercent: Int,
    ) {
        /** 终局标记：只跟透传档位走，进行中之外的档位均视为已终局。 */
        val finished: Boolean get() = status != BattleStatus.ONGOING
    }

    /**
     * 投影一场战役当前进度。
     *
     * @param def 胜利条件定义（口径与 [VictoryChecker.check] 同一份 [VictoryDef]）。
     * @param corps 场上军队运行态；与 checker 同源，缺编空表允许，进度回落 0。
     * @param turn 当前回合；[snapshot] 提供时回合数以快照为准。
     * @param duration 回合上限；<=0 时按「已撑满」兜底，避免除零。
     * @param captureHoldTurns 据点被目标 side 连续占领回合数（key = 据点标识），仅 CAPTURE 消费。
     * @param pointHolders 据点当前占据方表（key = 据点标识，value = sideId），仅 DEFEND 消费。
     * @param alliedSideIds 盟友 sideId 集合；空集即无盟友，谓词有空值守卫。
     * @param snapshot 不可变快照；终局 [BattleStatus] 与胜者 [winnerSide] 只从这里透传，
     *        缺省按进行中回退。投影层不调用 checker 反推终局，避免与裁决层各算一套。
     */
    fun project(
        def: VictoryDef,
        corps: List<Corps>,
        turn: Int,
        duration: Int,
        captureHoldTurns: Map<String, Int>,
        pointHolders: Map<String, String>,
        alliedSideIds: Set<String>,
        snapshot: TurnSnapshot? = null,
    ): ProgressProjection {
        val root = projectCondition(
            def = def,
            corps = corps,
            turn = turn,
            duration = duration,
            captureHoldTurns = captureHoldTurns,
            pointHolders = pointHolders,
            alliedSideIds = alliedSideIds,
        )
        // 终局档位 / 胜者只透传快照；快照缺失（引擎内联调用尚未出快照）按进行中兜底，不臆造胜者。
        val status = snapshot?.status ?: BattleStatus.ONGOING
        val winnerSide = snapshot?.winnerSide
        val outTurn = snapshot?.turn ?: turn
        return ProgressProjection(
            status = status,
            winnerSide = winnerSide,
            turn = outTurn,
            duration = duration,
            conditions = root.children ?: listOf(root),
            overallPercent = root.percent,
        )
    }

    /** 递归投影单条条件；COMPOUND 展开子条件并挂在 [ConditionProgress.children]。 */
    private fun projectCondition(
        def: VictoryDef,
        corps: List<Corps>,
        turn: Int,
        duration: Int,
        captureHoldTurns: Map<String, Int>,
        pointHolders: Map<String, String>,
        alliedSideIds: Set<String>,
    ): ConditionProgress {
        return when (def.type) {
            VictoryType.ANNIHILATE -> annihilate(def, corps)
            VictoryType.CAPTURE -> capture(def, captureHoldTurns)
            VictoryType.DEFEND -> defend(def, corps, pointHolders, alliedSideIds, turn, duration)
            VictoryType.ESCAPE -> escape(def, corps)
            VictoryType.REACH_POINT -> reachPoint(def, corps)
            VictoryType.ROUT -> rout(def, corps, alliedSideIds)
            VictoryType.COMPOUND -> compound(
                def = def,
                corps = corps,
                turn = turn,
                duration = duration,
                captureHoldTurns = captureHoldTurns,
                pointHolders = pointHolders,
                alliedSideIds = alliedSideIds,
            )
        }
    }

    /** 歼灭：目标不在场 / 已歼 / 已降即达标；梯度按累计损失占初始兵力（现存 + 损失）比例。 */
    private fun annihilate(def: VictoryDef, corps: List<Corps>): ConditionProgress {
        val target = corps.firstOrNull { it.id == def.target }
        val met = target == null || !target.alive || target.surrendered
        val frac = when {
            met -> 1.0
            target == null -> 1.0
            else -> {
                val total = target.strength + target.losses
                if (total <= 0.0) 0.0 else target.losses / total
            }
        }
        val detail = when {
            target == null -> "目标不在场上"
            met -> "目标已被歼灭或投降"
            else -> "目标残力 ${target.strength}，累计损失 ${target.losses}"
        }
        return ConditionProgress(VictoryType.ANNIHILATE, met, clampPercent(frac), detail)
    }

    /** 占点：连续占领回合数达到 [VictoryDef.holdTurns] 即达标；梯度为已守回合占比。 */
    private fun capture(def: VictoryDef, captureHoldTurns: Map<String, Int>): ConditionProgress {
        val held = def.point?.let { captureHoldTurns[pointKey(it)] } ?: 0
        val need = def.holdTurns
        val met = need > 0 && held >= need
        val frac = if (need <= 0) 1.0 else held.toDouble() / need
        val detail = "已占领 $held/$need 回合"
        return ConditionProgress(VictoryType.CAPTURE, met, clampPercent(frac), detail)
    }

    /** 防守：撑满回合且据点未失守、防守方尚存即达标；梯度按已撑回合占上限比例。 */
    private fun defend(
        def: VictoryDef,
        corps: List<Corps>,
        pointHolders: Map<String, String>,
        alliedSideIds: Set<String>,
        turn: Int,
        duration: Int,
    ): ConditionProgress {
        val defenders = corps.filter { it.sideId == def.side && it.combatReady() }
        val holder = def.point?.let { pointHolders[pointKey(it)] }
        // 失守谓词复用 checker 收口的友方判定：己方 / 盟友占据不算失守，口径不另立一套。
        val lost = holder != null && !VictoryChecker.isFriendlySide(def.side, holder, alliedSideIds)
        val elapsed = if (duration <= 0) 1.0 else turn.toDouble() / duration
        val met = !lost && defenders.isNotEmpty() && turn >= duration
        val detail = "撑过 $turn/$duration 回合" + if (lost) "，据点已被非友方占据" else ""
        return ConditionProgress(VictoryType.DEFEND, met, clampPercent(elapsed), detail)
    }

    /** 逃脱：目标可战且进入抵达半径即达标；梯度按目标到逃脱点的剩余距离收敛。 */
    private fun escape(def: VictoryDef, corps: List<Corps>): ConditionProgress {
        val target = corps.firstOrNull { it.id == def.target }
        val point = def.point
        val reached = target != null && target.combatReady() && point != null &&
            distanceKm(target, point) <= VictoryChecker.REACH_RADIUS_KM
        val frac = if (point == null || target == null) 0.0 else {
            val d = distanceKm(target, point)
            1.0 - (d / (VictoryChecker.REACH_RADIUS_KM * 2.0)).coerceIn(0.0, 1.0)
        }
        val detail = if (reached) "目标已抵达逃脱点" else "目标距逃脱点 ${formatKm(distanceOrNull(target, point))}"
        return ConditionProgress(VictoryType.ESCAPE, reached, clampPercent(frac), detail)
    }

    /** 抵达：任一己方可战军队进入抵达半径即达标；梯度取离点最近的己方军距离收敛。 */
    private fun reachPoint(def: VictoryDef, corps: List<Corps>): ConditionProgress {
        val point = def.point
        val own = corps.filter { it.sideId == def.side && it.combatReady() }
        val reached = point != null && own.any { distanceKm(it, point) <= VictoryChecker.REACH_RADIUS_KM }
        val frac = if (point == null || own.isEmpty()) 0.0 else {
            val best = own.minOf { distanceKm(it, point) }
            1.0 - (best / (VictoryChecker.REACH_RADIUS_KM * 2.0)).coerceIn(0.0, 1.0)
        }
        val detail = if (reached) "我方军队已抵达目标点" else "最近己方军距目标点 ${formatKm(bestOrNull(own, point))}"
        return ConditionProgress(VictoryType.REACH_POINT, reached, clampPercent(frac), detail)
    }

    /** 溃退：敌军（非己方非盟友可战）全部 BROKEN 即达标；梯度为已溃散敌军占比。 */
    private fun rout(def: VictoryDef, corps: List<Corps>, alliedSideIds: Set<String>): ConditionProgress {
        val enemies = corps.filter {
            it.sideId != def.side && it.sideId !in alliedSideIds && it.combatReady()
        }
        val routedCount = enemies.count { it.morale == Morale.BROKEN }
        val met = enemies.isNotEmpty() && enemies.all { it.morale == Morale.BROKEN }
        val frac = if (enemies.isEmpty()) 0.0 else routedCount.toDouble() / enemies.size
        val detail = "敌军溃散 $routedCount/${enemies.size}"
        return ConditionProgress(VictoryType.ROUT, met, clampPercent(frac), detail)
    }

    /** 组合：OR 取子条件最大值 / 任一达标，AND 取最小值 / 全部达标；子条件随 [children] 展开。 */
    private fun compound(
        def: VictoryDef,
        corps: List<Corps>,
        turn: Int,
        duration: Int,
        captureHoldTurns: Map<String, Int>,
        pointHolders: Map<String, String>,
        alliedSideIds: Set<String>,
    ): ConditionProgress {
        val children = def.sub.map {
            projectCondition(it, corps, turn, duration, captureHoldTurns, pointHolders, alliedSideIds)
        }
        val isOr = def.op.equals("OR", ignoreCase = true)
        val met = if (isOr) children.any { it.met } else children.all { it.met }
        val frac = when {
            children.isEmpty() -> 0.0
            isOr -> children.maxOf { it.percent / 100.0 }
            else -> children.minOf { it.percent / 100.0 }
        }
        val detail = "组合条件（${def.op.ifBlank { "AND" }}）：${children.size} 条子条件"
        return ConditionProgress(
            type = VictoryType.COMPOUND,
            met = met,
            percent = clampPercent(frac),
            detail = detail,
            children = children,
        )
    }

    /** 据点标识：lng,lat 各四位小数，与 [VictoryChecker] 私有 pointKey 同一口径。 */
    private fun pointKey(point: Geo): String =
        "${"%.4f".format(point.lng)},${"%.4f".format(point.lat)}"

    /** 到点直线距离（公里）；距离系数 111.32 与 checker 抵达口径一致。 */
    private fun distanceKm(corps: Corps, point: Geo): Double {
        val dLat = abs(corps.latLng.lat - point.lat) * 111.32
        val dLng = abs(corps.latLng.lng - point.lng) * 111.32
        return hypot(dLat, dLng)
    }

    private fun distanceOrNull(target: Corps?, point: Geo?): Double? =
        if (target == null || point == null) null else distanceKm(target, point)

    private fun bestOrNull(own: List<Corps>, point: Geo?): Double? =
        if (point == null || own.isEmpty()) null else own.minOf { distanceKm(it, point) }

    private fun formatKm(km: Double?): String =
        if (km == null) "未知" else "${"%.1f".format(km)} 公里"

    /** 比率钳到 0..1 再折算 0..100 整数；四舍五入，不允许负进度或超百。 */
    private fun clampPercent(frac: Double): Int =
        (frac.coerceIn(0.0, 1.0) * 100.0).roundToInt()
}
