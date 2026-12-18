package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.CorpsDiff
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.DiffField
import io.legado.app.ui.map.crossing.model.Morale
import io.legado.app.ui.map.crossing.model.TurnDiff

/**
 * M2 史实对照分支线 · 差异短句注释纯函数（纯 JVM：无状态持有、无时钟、无随机数、不引 Android / Compose 类型）。
 *
 * 为什么独立成件：[HistoryComparer] 只产出结构化的 [TurnDiff] 差异条目；UI 分支线需要把这些条目
 * 折成一行行克制短句挂在差异旁。文案口径收口在本件，壳层只消费出参字符串，不自行拼差异话术。
 *
 * 文案边界（适用条件）：
 * 1. 只转述快照里的真实数值与实体名（回合号、军队名、兵力 / 士气 / 位置 / 存亡 / 暴露刻度），
 *    数值原样带出，不四舍五入、不替换成形容性刻度；
 * 2. 不替史载补结论：基线缺失由独立入口 [baselineMissingNotes] 出一句克制提示，正文入口见空即空，
 *    不伪造史载回合、不猜史载结局；
 * 3. 口吻克制：不说教、不掉书袋、不写格言式判语；[FORBIDDEN_WORDS] 所列宿命 / 鼓动措辞一律不进注释。
 *
 * 不改写输入：本件只读快照与差异条目，不做防御性拷贝，也不回写任何军队 / 快照状态。
 */
object HistoryContrastNote {

    /** 基线缺失提示：无史载线可校，句中不带任何实体名，避免把「无基线」渲染成「史载一致」。 */
    const val BASELINE_MISSING_NOTE: String = "无史实基线：本次推演未对照到史载线，不与史载相校。"

    /** 禁用措辞：宿命 / 鼓动 / 判语类词，注释逐行不得出现；单测逐行对照本表。 */
    val FORBIDDEN_WORDS: List<String> = listOf(
        "必胜", "命运", "奇迹", "加油", "必将", "宿命", "天意",
    )

    /**
     * 把对比条目折成注释行；每条军队差异 / 档位差异 / 单侧事件各占一行，顺序与入参条目一致。
     *
     * @param diffs [HistoryComparer.compare] 的真实产出；为 null 或空表时返回空列表（壳层自行决定空态兜底），不抛异常。
     * @return 不可变短句列表；完全一致的回合不出行。
     */
    fun notes(diffs: List<TurnDiff>?): List<String> {
        val safe = diffs.orEmpty()
        if (safe.isEmpty()) return emptyList()
        return safe.flatMap { turnNotes(it) }
    }

    /**
     * 基线缺失专用入口：史载线未注入或为空时，壳层改调本件出一句克制提示，
     * 而不是走 [notes] 空列表留白。提示不含任何实体名，也不替史载下判断。
     */
    fun baselineMissingNotes(): List<String> = listOf(BASELINE_MISSING_NOTE)

    /** 单回合条目折行：缺侧占位 → 军队逐行差异 → 档位 / 胜负差异 → 单侧事件；一致回合不出行。 */
    private fun turnNotes(diff: TurnDiff): List<String> {
        if (diff.missingSide) {
            return listOf("回合 ${diff.turn}：史载线未推进到本回合，暂不对照")
        }
        if (diff.turnIdentical) return emptyList()

        val corpsLines = diff.corps.filter { it.different }.mapNotNull { corpsLine(diff, it) }
        val resultLine = resultLine(diff)
        val eventLines = eventLines(diff)
        return corpsLines + listOfNotNull(resultLine) + eventLines
    }

    /** 单支军队差异行：回合号与军队名在前，各差异刻度按 [DiffField] 逐项带出两侧真实值。 */
    private fun corpsLine(diff: TurnDiff, corps: CorpsDiff): String? {
        val left = diff.left?.corps?.firstOrNull { it.id == corps.corpsId }
        val right = diff.right?.corps?.firstOrNull { it.id == corps.corpsId }
        val parts = corps.fields.mapNotNull { describe(it, left, right) }
        if (parts.isEmpty()) return null
        return "回合 ${diff.turn} · ${corps.name}：${parts.joinToString("；")}"
    }

    /** 按差异维度拼两侧刻度；一侧缺编时如实写「缺编」，不拿零值冒充。 */
    private fun describe(field: DiffField, left: CorpsView?, right: CorpsView?): String = when (field) {
        DiffField.STRENGTH -> "兵力 ${num(left?.strength)} 对 ${num(right?.strength)}"
        DiffField.STATUS -> "存亡 ${stateLabel(left)} 对 ${stateLabel(right)}"
        DiffField.MORALE -> "士气 ${moraleLabel(left?.morale)} 对 ${moraleLabel(right?.morale)}"
        DiffField.POSITION -> "位置 (${coord(left)}) 对 (${coord(right)})"
        DiffField.EXPOSED -> "暴露 ${exposedLabel(left?.exposed)} 对 ${exposedLabel(right?.exposed)}"
    }

    /** 战役档位 / 胜负归属差异行；胜负名优先沿用快照原值，缺省回落档位标签。 */
    private fun resultLine(diff: TurnDiff): String? {
        if (!diff.resultDiff) return null
        val left = diff.winnerLeft ?: statusLabel(diff.statusLeft) ?: "未记"
        val right = diff.winnerRight ?: statusLabel(diff.statusRight) ?: "未记"
        return "回合 ${diff.turn}：推演线 $left，史载线 $right"
    }

    /** 单侧事件行：事件文案取自快照原文，不缩写、不改写；两侧独有各列一行。 */
    private fun eventLines(diff: TurnDiff): List<String> {
        val left = diff.eventOnlyLeft.map { "推演线独有「${it.text}」" }
        val right = diff.eventOnlyRight.map { "史载线独有「${it.text}」" }
        return (left + right).map { "回合 ${diff.turn}：$it" }
    }

    private fun num(value: Double?): String = value?.toString() ?: "缺编"

    private fun coord(view: CorpsView?): String =
        if (view == null) "缺编" else "${view.lat}, ${view.lng}"

    private fun stateLabel(view: CorpsView?): String = when {
        view == null -> "缺编"
        !view.alive -> "溃散"
        view.surrendered -> "投降"
        else -> "在阵"
    }

    private fun moraleLabel(morale: Morale?): String = when (morale) {
        Morale.HIGH -> "高昂"
        Morale.STEADY -> "平稳"
        Morale.WAVERING -> "动摇"
        Morale.BROKEN -> "溃散"
        null -> "缺编"
    }

    private fun exposedLabel(exposed: Boolean?): String = when (exposed) {
        true -> "暴露"
        false -> "隐蔽"
        null -> "缺编"
    }

    private fun statusLabel(status: BattleStatus?): String = when (status) {
        BattleStatus.ONGOING -> "相持"
        BattleStatus.VICTORY -> "胜"
        BattleStatus.DEFEAT -> "败"
        BattleStatus.DRAW -> "平"
        null -> "未记"
    }
}
