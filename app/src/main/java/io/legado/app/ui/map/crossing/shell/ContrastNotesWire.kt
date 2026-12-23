package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.HistoryComparer
import io.legado.app.ui.map.crossing.engine.HistoryContrastNote
import io.legado.app.ui.map.crossing.model.TurnDiff
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * P3-15 史实对照注记壳层纯函数接线：玩家推演线 × 史载基线线 → 注记行 + 结构化差异条目 + 基线缺失标记。
 *
 * 为什么单独一层：对照口径归 [HistoryComparer]、短句文案口径归 [HistoryContrastNote]，本层只做只读
 * 装配，壳层不自己拼差异话术、不硬编码任何史实。基线线为只读注入，不回写控制器、不参与推演裁决、
 * 不与玩家线混写 history。
 *
 * 降级口径：基线 null / 空表时不调对照比较，直接走 [HistoryContrastNote.baselineMissingNotes] 的
 * 单句提示；此时禁止把「无史载」渲染成「史载一致」。
 */
internal data class ContrastNotesResult(
    /** 给壳层逐行渲染的注记短句；顺序与差异条目逐回合对齐，一致回合不出行。 */
    val notes: List<String>,
    /** 对照比较产出的结构化差异条目；基线缺失时为空列表，供单测与后续面板按回合回看。 */
    val diffs: List<TurnDiff>,
    /** 基线是否缺失（null / 空表）；为 true 时 [notes] 只有基线缺失提示句。 */
    val baselineMissing: Boolean,
)

/**
 * 装配史实对照注记。入参两条线均为不可变快照列表，本件只读取引用，不修改快照、不做防御性拷贝。
 */
internal object ContrastNotesWire {

    /**
     * @param player 玩家当前推演线；可为 null / 空表（壳层尚未推进）。
     * @param baseline 史载基线快照线：由基线工厂按战役资产无头回放生成，只读注入，
     *        不参与裁决；null / 空表走基线缺失提示句。
     */
    fun assemble(
        player: List<TurnSnapshot>?,
        baseline: List<TurnSnapshot>?,
    ): ContrastNotesResult {
        // 基线缺失：不伪造史载回合、不补基线线，只出一句克制提示；标记位交壳层区分渲染口径。
        if (baseline.isNullOrEmpty()) {
            return ContrastNotesResult(
                notes = HistoryContrastNote.baselineMissingNotes(),
                diffs = emptyList(),
                baselineMissing = true,
            )
        }
        val diffs = HistoryComparer.compare(player, baseline)
        return ContrastNotesResult(
            notes = HistoryContrastNote.notes(diffs),
            diffs = diffs,
            baselineMissing = false,
        )
    }
}
