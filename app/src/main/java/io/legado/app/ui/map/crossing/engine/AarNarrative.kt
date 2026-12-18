package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import kotlin.math.roundToInt

/**
 * AAR（战后复盘）叙述生成器：把一串回合快照翻成几行克制的可读复盘。
 *
 * 纯 JVM 纯函数：不读时钟、不取随机、不持状态；入参快照与其中军队一律不改。
 * 叙述口径（剑来美学）：
 *  - 每行一个可记的画面或数字；短句留白，名词动词扛画面；
 *  - 刻度只取快照事实：回合号、兵力整数、军名；不泼洒形容词；
 *  - 去格言化：不写励志金句、不贴立场标签、不旁白说教；
 *  - 情报雾纪律：未观测敌军（[CorpsView.observed] = false）整支不进叙述，
 *    其掩码字段（意图 / 目标点 / 坐标）一律不引用；数据不足就留白，不补想象。
 *
 * 只消费兵力、回合、存亡等可观测事实；[TurnSnapshot.events] 属壳层事件日志口径，
 * 复盘不转述其文案，避免事件流与复盘两层旁白重复。
 */
object AarNarrative {

    /**
     * 复盘成品。[lines] 为终稿短句；刻度原值另存，供壳层按需排版或二次比对，
     * 不强迫壳层从文案里反推数字。
     *
     * 更名为 [AarNarrativeText]：GOTY-05 分支 AarScorer.kt 已在本 engine 包顶层占用
     * `AarReport`，两支并入 main 会触发同名重复声明，故叙述成品改用新名；字段与口径不变。
     */
    data class AarNarrativeText(
        val lines: List<String>,
        val turnCount: Int,
        val ownOpeningStrength: Int?,
        val ownClosingStrength: Int?,
        val heaviestLossTurn: Int?,
        val firstContactTurn: Int?,
    )

    /**
     * 生成复盘叙述。
     *
     * @param snapshots 回合快照链；空链返回一句克制兜底，不抛。
     * @param ownSideId 己方阵营 id；仅用于划分己方 / 敌方，不参与文案贴标签。
     */
    fun narrate(snapshots: List<TurnSnapshot>, ownSideId: String): AarNarrativeText {
        if (snapshots.isEmpty()) {
            return AarNarrativeText(
                lines = listOf("尚无回合快照。"),
                turnCount = 0,
                ownOpeningStrength = null,
                ownClosingStrength = null,
                heaviestLossTurn = null,
                firstContactTurn = null,
            )
        }

        // 按回合号升序，同号按入参先后；叙述不依赖调用方传参顺序。
        val ordered = snapshots
            .mapIndexed { index, snapshot -> index to snapshot }
            .sortedBy { (_, snapshot) -> snapshot.turn }
            .map { (_, snapshot) -> snapshot }

        val opening = ordered.first()
        val closing = ordered.last()

        val ownOpening = ownStrength(opening, ownSideId)
        val ownClosing = ownStrength(closing, ownSideId)
        val enemyOpening = observedEnemy(opening)

        val heaviest = heaviestLoss(ordered, ownSideId)
        val contact = firstContact(ordered)

        val lines = mutableListOf<String>()
        lines += openingLine(opening, ownOpening, enemyOpening)
        heaviest?.let { lines += lossLine(it) }
        contact?.let { lines += contactLine(it) }
        lines += closingLine(closing, ownClosing)

        return AarNarrativeText(
            lines = lines,
            turnCount = ordered.size,
            ownOpeningStrength = ownOpening,
            ownClosingStrength = ownClosing,
            heaviestLossTurn = heaviest?.turn,
            firstContactTurn = contact?.turn,
        )
    }

    // ── 兵力归总：只计存活、未投降、兵力大于零的军；未观测敌军不计入任何数字 ──

    private fun ownStrength(snapshot: TurnSnapshot, ownSideId: String): Int =
        snapshot.corps
            .filter { it.sideId == ownSideId && combatReady(it) }
            .sumOf { it.strength }
            .roundToInt()

    /**
     * 可观测敌军。按 [CorpsView.role] 判敌方（盟友 role=ALLY 不计入敌军），
     * 再叠 [CorpsView.observed] 情报闸：未探明的敌军整支排除，不泄其掩码字段。
     */
    private fun observedEnemy(snapshot: TurnSnapshot): List<CorpsView> =
        snapshot.corps.filter { it.role == FactionRole.ENEMY && it.observed && combatReady(it) }

    private fun combatReady(corps: CorpsView): Boolean =
        corps.alive && !corps.surrendered && corps.strength > 0.0

    private data class LossTurn(val turn: Int, val before: Int, val after: Int)

    /** 最大单回合己方折损；无减员则 null。 */
    private fun heaviestLoss(ordered: List<TurnSnapshot>, ownSideId: String): LossTurn? {
        var best: LossTurn? = null
        for (index in 1..ordered.lastIndex) {
            val prev = ownStrength(ordered[index - 1], ownSideId)
            val cur = ownStrength(ordered[index], ownSideId)
            val drop = prev - cur
            if (drop > 0 && (best == null || drop > best.before - best.after)) {
                best = LossTurn(turn = ordered[index].turn, before = prev, after = cur)
            }
        }
        return best
    }

    private data class ContactTurn(val turn: Int, val enemyName: String)

    /** 首次出现可观测敌军的回合；开局即见则不再单列首见。 */
    private fun firstContact(ordered: List<TurnSnapshot>): ContactTurn? {
        for (index in 1..ordered.lastIndex) {
            val enemies = observedEnemy(ordered[index])
            if (enemies.isNotEmpty()) {
                return ContactTurn(turn = ordered[index].turn, enemyName = enemies.first().name)
            }
        }
        return null
    }

    // ── 文案行：每行带一个刻度（回合号 / 兵力 / 军名），不加形容词与评判 ──

    private fun openingLine(
        snapshot: TurnSnapshot,
        own: Int,
        enemy: List<CorpsView>,
    ): String {
        val base = "第${snapshot.turn}回合开局：己方兵力 $own。"
        return if (enemy.isEmpty()) {
            "$base 敌军尚未探明。"
        } else {
            val enemyStrength = enemy.sumOf { it.strength }.roundToInt()
            "$base 可观测敌军 $enemyStrength。"
        }
    }

    private fun lossLine(loss: LossTurn): String =
        "第${loss.turn}回合折损最重，己方兵力由 ${loss.before} 降至 ${loss.after}。"

    private fun contactLine(contact: ContactTurn): String =
        "第${contact.turn}回合首见敌军：${contact.enemyName}。"

    private fun closingLine(snapshot: TurnSnapshot, own: Int): String {
        val verdict = when (snapshot.status) {
            BattleStatus.VICTORY -> "胜"
            BattleStatus.DEFEAT -> "败"
            BattleStatus.DRAW -> "平"
            BattleStatus.ONGOING -> "未分胜负"
        }
        return "第${snapshot.turn}回合收束：$verdict，己方余兵 $own。"
    }
}
