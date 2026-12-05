package io.legado.app.ui.map.view.astro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.EraPhase
import io.legado.app.ui.map.host.EraSliderDebounce
import io.legado.app.ui.map.host.EraState

/**
 * FU-236 朝代滑条视觉层（乙-3 天球与历法盘，挂载 D17；规格 §FU-236）。
 *
 * 规则：拖动必须防抖（≥80ms，口径沿用 host [EraSliderDebounce]）；拖动中不重建
 * marker 集合，只改可见性——槽位 id 序列在拖动前后逐位一致，可见标记位由帧快照表达。
 *
 * 三态落点：
 *  - 无数据（EMPTY）→ 控件禁用 + 空态提示；
 *  - 加载（LOADING）→ 上一帧骨架；
 *  - 失败（FAILED）→ 保留上一帧 + 明确原因；就绪（READY）回写朝代 / 可见标注。
 *
 * Host 侧 [EraState] 只读引用；渲染层不持 View、不读系统时钟（时钟由 host 注入）。
 */

/** 标注槽位：id 恒定，visible 表达拖动中的可见性变更（不重建集合）。 */
data class EraMarkerSlot(
    val id: String,
    val visible: Boolean,
)

/** 朝代滑条视觉帧：由 [EraState] 纯算拆出渲染清单。 */
data class EraSliderVisualFrame(
    val phase: EraPhase,
    val enabled: Boolean,
    val dragging: Boolean,
    val year: Int,
    val dynasty: String,
    val visibleMarks: Int,
    val slots: List<EraMarkerSlot>,
    val showMessage: Boolean,
    val message: String?,
)

/** FU-236 朝代滑条视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object EraSliderVisualPlan {

    /** 防抖最小落地间隔（ms）：沿用 host 冻结口径 ≥80ms。 */
    const val MIN_INTERVAL_MS: Long = EraSliderDebounce.MIN_INTERVAL_MS

    /** 由 host 快照与 marker 清单推导视觉帧。 */
    fun build(state: EraState, markerIds: List<String>): EraSliderVisualFrame {
        val enabled = state.phase != EraPhase.EMPTY
        val visibleCount = if (state.phase == EraPhase.READY) state.visibleMarks else 0
        val slots = markerIds.mapIndexed { index, id ->
            EraMarkerSlot(id = id, visible = index < visibleCount)
        }
        return EraSliderVisualFrame(
            phase = state.phase,
            enabled = enabled,
            dragging = state.dragging,
            year = state.year,
            dynasty = state.dynasty,
            visibleMarks = visibleCount,
            slots = slots,
            showMessage = state.phase != EraPhase.READY,
            message = state.message,
        )
    }

    /** 防抖口径：窗口内（<80ms）不落地可见性变更；相等边界 80ms 放行。 */
    fun shouldCommitDrag(lastChangeMs: Long, nowMs: Long): Boolean =
        EraSliderDebounce.shouldDispatch(lastChangeMs, nowMs)

    /** 拖动前后 marker 集合不重建：id 序列逐位相等。 */
    fun markerSequenceUnchanged(before: List<String>, after: List<String>): Boolean = before == after

    /** 可见标注条数：与槽位中 visible 位一致。 */
    fun visibleSlotCount(slots: List<EraMarkerSlot>): Int = slots.count { it.visible }

    /** 年份标签；未定位（0 年）回落占位符，不编公元年。 */
    fun yearLabel(year: Int): String = if (year <= 0) "—" else "公元 $year 年"

    /** 朝代标签；未解得回落占位符。 */
    fun dynastyLabel(dynasty: String): String = dynasty.ifEmpty { "朝代未解得" }
}

/**
 * FU-236 朝代滑条 Composable。
 *
 * @param state host 侧不可变快照。
 * @param markerIds marker 主键清单（拖动全程只读，不重建）。
 * @param modifier 外层修饰符。
 */
@Composable
fun EraSliderView(
    state: EraState,
    markerIds: List<String> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val frame = EraSliderVisualPlan.build(state, markerIds)
    Column(modifier = modifier.padding(12.dp)) {
        Row {
            BasicText(EraSliderVisualPlan.dynastyLabel(frame.dynasty))
            BasicText("　" + EraSliderVisualPlan.yearLabel(frame.year))
            if (frame.dragging) {
                BasicText("　拖动中")
            }
        }

        Row(modifier = Modifier.padding(vertical = 8.dp)) {
            frame.slots.forEach { slot ->
                BasicText(if (slot.visible) "● ${slot.id}" else "○ ${slot.id}")
            }
        }

        if (frame.showMessage) {
            frame.message?.let { BasicText(it) }
        }
    }
}
