package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.EventAttribution
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import kotlin.math.roundToInt

/**
 * 战后复盘档案评分器（GOTY 机制 M1 / AAR Scorecard；纯 JVM、纯函数）。
 *
 * 职责：终局后对整条回合快照链离线评分，产出一张可读成绩单——四维分项分（目标达成 / 兵力保全 /
 * 情报使用 / 节奏效率）、总分、星级、关键回合索引与评语条目。评分不回写控制器、不持有运行态、
 * 不读时钟、不取随机数；同一快照链两次调用结果逐字段相等（确定性，断言见 AarScorerTest）。
 *
 * 数据边界（只认基线快照层真实可得字段，不造假字段）：
 * - [TurnSnapshot] 由 CampaignController.snapshot 装配；当前 [CorpsView] 不透出高地 /
 *   地形类别 / 累计 losses（缺口见差距审计「详情卡字段回填」条目），因此本评分器不设「地形利用」
 *   维度：高地占隘在快照层无字段可读，禁止按经纬度臆造地形。待视图层透出 highGround /
 *   TerrainKind 后，再在 [Dimension] 表补地形维并表驱动校准。
 * - 保全口径以每支军首现回合 strength 为初始兵力、末现回合 strength 为现存兵力（守恒锚点：兵力
 *   只减不增且非负），差额即累计损耗；运行态 losses 不下发视图，评分层不回读活栈。
 * - 快照链不带战役时长上限，节奏维以「回合接战活跃度」近似；待 duration 透出后再按「窗口期内
 *   决战」口径校准，当前近似口径在评语与交付报告中明示。
 */
object AarScorer {

    /** 评分维度：权重之和为 1.00；权重理由写在各维注释。 */
    enum class Dimension(val label: String, val weight: Double) {
        /** 目标达成权重最高：复盘首先回答「这仗打赢了没有」。 */
        GOAL("目标达成", 0.35),

        /** 兵力保全次之：有生力量留存是代价控制的直接口径。 */
        PRESERVATION("兵力保全", 0.30),

        /** 节奏效率：相持与速决的折衷权重。 */
        TEMPO("节奏效率", 0.20),

        /** 情报使用权重最低：侦察是手段，目标与代价才是复盘主项。 */
        INTEL("情报使用", 0.15),
    }

    /** 进攻类意图：情报维据此判定「未侦察状态下冒进」；据守 / 撤退 / 支援不计入冒进。 */
    private val AGGRESSIVE_INTENTS = setOf(
        Intent.FIGHT, Intent.ROUT, Intent.BREAKOUT, Intent.AMBUSH,
        Intent.ADVANCE, Intent.FLANK, Intent.SEIZE, Intent.RAPID,
    )

    /** 浮点容差：兵力差低于该值视为无损耗，避免尾数抖动记一笔伤亡。 */
    private const val EPS: Double = 1e-6

    /**
     * 对一条快照链评分。
     *
     * 入参为不可变快照列表；空链 / 单回合链返回降级报告，不抛异常。聚合按军 id 排序、按回合号
     * 排序遍历，保证输出与快照链传入顺序无关。
     */
    fun score(snapshots: List<TurnSnapshot>): AarReport {
        if (snapshots.isEmpty()) {
            return AarReport(
                goal = 0,
                preservation = 0,
                intel = 0,
                tempo = 0,
                total = 0,
                stars = 1,
                degraded = true,
                turnCount = 0,
                finalTurn = -1,
                finalStatus = null,
                winnerSide = null,
                keyTurns = emptyList(),
                notes = listOf("快照链为空，复盘降级：无事实可评分。"),
            )
        }
        val chain = snapshots.sortedBy { it.turn }
        val last = chain.last()
        // 单回合链无过程可比；终局仍 ONGOING 属未打完，两者都按降级报告出。
        val degraded = chain.size <= 1 || last.status == BattleStatus.ONGOING

        val goal = scoreGoal(last.status)
        val (preservation, preservationNotes) = scorePreservation(chain)
        val (intel, intelNotes) = scoreIntel(chain)
        val (tempo, tempoNotes, activeTurns) = scoreTempo(chain)

        val total = (goal * Dimension.GOAL.weight +
            preservation * Dimension.PRESERVATION.weight +
            intel * Dimension.INTEL.weight +
            tempo * Dimension.TEMPO.weight).roundToInt().coerceIn(0, 100)

        val keyTurns = buildKeyTurns(activeTurns.map { it.turn }, last.turn)

        val notes = buildList {
            add(goalNote(last.status, last.winnerSide))
            addAll(preservationNotes)
            addAll(intelNotes)
            addAll(tempoNotes)
        }

        return AarReport(
            goal = goal,
            preservation = preservation,
            intel = intel,
            tempo = tempo,
            total = total,
            stars = starsOf(total),
            degraded = degraded,
            turnCount = chain.size,
            finalTurn = last.turn,
            finalStatus = last.status,
            winnerSide = last.winnerSide,
            keyTurns = keyTurns,
            notes = notes,
        )
    }

    /** 目标维：终局状态对照胜利判定。平局只算半成；败北低分；未完局保守中性偏低，不把没打完的局记成达成。 */
    private fun scoreGoal(status: BattleStatus?): Int = when (status) {
        BattleStatus.VICTORY -> 100
        BattleStatus.DRAW -> 55
        BattleStatus.DEFEAT -> 15
        BattleStatus.ONGOING -> 35
        null -> 0
    }

    /**
     * 保全维：本方有生力量留存比例。
     *
     * 只计 [FactionRole.OWN] 本方军：盟友兵力由其阵营控制，复盘不替玩家记盟友损耗。初始兵力取
     * 首现回合 strength，现存兵力取末现回合 strength；初始 ≤ EPS 视为无兵力可保，记 0 分。
     */
    private fun scorePreservation(chain: List<TurnSnapshot>): Pair<Int, List<String>> {
        val initial = mutableMapOf<String, Double>()
        val final = mutableMapOf<String, Double>()
        val names = mutableMapOf<String, String>()
        for (snap in chain) {
            for (v in snap.corps) {
                initial.putIfAbsent(v.id, v.strength)
                final[v.id] = v.strength
                names[v.id] = v.name
            }
        }
        val ownIds = chain.asSequence().flatMap { it.corps.asSequence() }
            .filter { it.role == FactionRole.OWN }
            .map { it.id }
            .toSet()
        if (ownIds.isEmpty()) {
            return 0 to listOf("快照未含本方军队，保全口径缺失。")
        }
        var initSum = 0.0
        var finalSum = 0.0
        val lossNotes = mutableListOf<String>()
        for (id in ownIds.sorted()) {
            val i = initial[id] ?: 0.0
            val f = final[id] ?: 0.0
            initSum += i
            finalSum += f
            val loss = i - f
            if (loss > EPS) {
                lossNotes += "「${names[id]}」兵力 ${fmt(i)} → ${fmt(f)}，损耗 ${fmt(loss)}。"
            }
        }
        val ratio = if (initSum <= EPS) 0.0 else finalSum / initSum
        return (ratio * 100).coerceIn(0.0, 100.0).toInt() to lossNotes
    }

    /**
     * 情报维：已观测敌军占比为主，未侦察状态下冒进为辅。
     *
     * 冒进口径：本方存在进攻类意图，且场上仍有未观测敌军。无敌军时该维不适用，记中性 50。
     * 评语只报未观测数量，不点未侦察到的军名（其身份本就属情报盲区）。
     */
    private fun scoreIntel(chain: List<TurnSnapshot>): Pair<Int, List<String>> {
        val last = chain.last()
        val enemies = last.corps.filter { it.role == FactionRole.ENEMY }
        if (enemies.isEmpty()) {
            return 50 to listOf("场上无敌军，情报维度不适用。")
        }
        val observed = enemies.count { it.observed }
        val ratio = observed.toDouble() / enemies.size
        val ownAggressive = last.corps.any {
            it.role == FactionRole.OWN && it.intent != null && it.intent in AGGRESSIVE_INTENTS
        }
        val unseen = enemies.filter { !it.observed }
        val blindAdvance = ownAggressive && unseen.isNotEmpty()
        val score = ratio * 100 - if (blindAdvance) 25.0 else 0.0
        val notes = buildList {
            add("已观测敌军 $observed / ${enemies.size}。")
            if (unseen.isNotEmpty()) add("未观测敌军 ${unseen.size} 支，情报盲区未消。")
            if (blindAdvance) add("本方在仍有未观测敌军时采取进攻意图，属侦察不足下冒进。")
        }
        return score.coerceIn(0.0, 100.0).toInt() to notes
    }

    /**
     * 节奏维：接战回合占比。
     *
     * 活跃回合口径：本方军本回合暴露接战姿态，或回合内出现归属本方 / 敌方的行动条目。快照链不
     * 带战役时长上限，故以活跃度近似节奏；全程无动作记拖沓。不足两个回合的链该维不适用，记中性 50。
     */
    private fun scoreTempo(chain: List<TurnSnapshot>): Triple<Int, List<String>, List<TurnSnapshot>> {
        if (chain.size <= 1) {
            return Triple(50, listOf("快照链不足两个回合，节奏维度不适用。"), emptyList())
        }
        val active = chain.filter { snap ->
            snap.corps.any { it.role == FactionRole.OWN && it.exposed } ||
                snap.events.any {
                    it.attribution == EventAttribution.FRIENDLY ||
                        it.attribution == EventAttribution.ENEMY
                }
        }
        val activeRatio = active.size.toDouble() / chain.size
        val score = (activeRatio * 100).coerceIn(0.0, 100.0).toInt()
        val notes = buildList {
            if (active.isEmpty()) {
                add("全程无接战动作记录，节奏拖沓。")
            } else {
                val turns = active.map { it.turn }
                add("接战动作集中在第 ${turns.minOrNull()}–${turns.maxOrNull()} 回合（${active.size}/${chain.size} 回合）。")
            }
        }
        return Triple(score, notes, active)
    }

    /** 关键回合：首次接战回合 + 终局回合；两者相同只记一次。 */
    private fun buildKeyTurns(activeTurns: List<Int>, finalTurn: Int): List<Int> {
        val result = mutableListOf<Int>()
        activeTurns.firstOrNull()?.let { result += it }
        if (finalTurn !in result) result += finalTurn
        return result
    }

    private fun goalNote(status: BattleStatus?, winnerSide: String?): String {
        val label = status?.name ?: "UNKNOWN"
        val winner = winnerSide ?: "未定"
        return "终局状态：$label；胜方：$winner。"
    }

    /** 星级档位：90+ 五星，75+ 四星，60+ 三星，40+ 两星，其余一星。 */
    private fun starsOf(total: Int): Int = when {
        total >= 90 -> 5
        total >= 75 -> 4
        total >= 60 -> 3
        total >= 40 -> 2
        else -> 1
    }

    /** 兵力数值展示保留一位小数；只做展示格式化，不参与计分。 */
    private fun fmt(v: Double): String = "%.1f".format(v)
}

/**
 * 战后复盘档案（AAR 结果，纯数据，供壳层复盘卡 / 对照双栏消费）。
 *
 * 分项分与总分均钳制在 0..100；[degraded] 为 true 表示快照链过短 / 终局未完局，评语与分项
 * 仅供参考。[notes] 中出现的军队名 / 胜方标识全部取自快照链，不引用未出场对象。
 */
data class AarReport(
    val goal: Int,
    val preservation: Int,
    val intel: Int,
    val tempo: Int,
    val total: Int,
    val stars: Int,
    val degraded: Boolean,
    val turnCount: Int,
    val finalTurn: Int,
    val finalStatus: BattleStatus?,
    val winnerSide: String?,
    val keyTurns: List<Int>,
    val notes: List<String>,
)
