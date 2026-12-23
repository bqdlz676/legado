package io.legado.app.core.host.inktable

import io.legado.app.core.host.inktable.InktableEvent
import io.legado.app.core.host.inktable.InktableMark
import io.legado.app.core.host.inktable.InktableStage
import io.legado.app.core.host.inktable.InktableState
import io.legado.app.core.host.inktable.InktableStats
import io.legado.app.core.host.inktable.TableItem

/**
 * 墨案状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [InktableEvent]，依据本包冻结的迁移规则产出下一个 [InktableState] 与显式
 * [InktableStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：deskWidth 钳到 [320,1600] dp，越界计 clamped；
 * - 判据②：x / y 钳到 [0,1]，越界计 clamped；
 * - 判据③：同 name 重复保留先到者，计 deduped；
 * - 判据④：器物超过 6 件只保留前 6 件，计 trimmed；
 * - 判据⑤：deskWidth 变化时 x 按新旧宽度比例重映射，计 remapped；
 * - 判据⑥：Ready 常规；Degraded 有 clamped / deduped / trimmed / remapped；Empty 无器物；Failed 保留位。
 */
class InktableHost {

    /** 当前书案快照（不可变，外部只读）。 */
    var state: InktableState = InktableState(items = emptyList(), deskWidth = DESK_DEFAULT)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InktableStage = InktableStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InktableMark = InktableMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InktableStats = InktableStats.Empty
        private set

    /** 是否出现过 clamped / deduped / trimmed / remapped；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: InktableEvent): InktableState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InktableEvent.DataReady -> onDataReady(event.items)
            is InktableEvent.SetDesk -> onSetDesk(event.width)
            is InktableEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawItems: List<TableItem>): InktableState {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<TableItem>()
        var rejected = false
        var clamped = false
        var deduped = false
        var trimmed = false

        for (raw in rawItems) {
            // 非有限（NaN / Infinite）坐标拒入，不计入案面序列。
            val finite = !raw.x.isNaN() && !raw.x.isInfinite() &&
                !raw.y.isNaN() && !raw.y.isInfinite()
            if (!finite) {
                rejected = true
                continue
            }
            // 判据③：同名去重，先到者保留。
            if (!seen.add(raw.name)) {
                deduped = true
                continue
            }
            val xClamped = raw.x < COORD_MIN || raw.x > COORD_MAX
            val yClamped = raw.y < COORD_MIN || raw.y > COORD_MAX
            if (xClamped || yClamped) {
                clamped = true
            }
            kept.add(
                TableItem(
                    name = raw.name,
                    x = raw.x.coerceIn(COORD_MIN, COORD_MAX),
                    y = raw.y.coerceIn(COORD_MIN, COORD_MAX),
                ),
            )
        }

        // 判据④：超过 6 件只保留前 6 件。
        val finalItems: List<TableItem> = if (kept.size > MAX_ITEMS) {
            trimmed = true
            kept.take(MAX_ITEMS)
        } else {
            kept
        }

        state = InktableState(items = finalItems, deskWidth = state.deskWidth)
        lastMark = when {
            rejected -> InktableMark.REJECTED
            trimmed -> InktableMark.TRIMMED
            deduped -> InktableMark.DEDUPED
            clamped -> InktableMark.CLAMPED
            else -> InktableMark.PLAIN
        }
        degradedSeen = degradedSeen || clamped || deduped || trimmed
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + if (rejected) 1 else 0,
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            dedupedCount = stats.dedupedCount + if (deduped) 1 else 0,
            trimmedCount = stats.trimmedCount + if (trimmed) 1 else 0,
        )
        refreshStage()
        return state
    }

    private fun onSetDesk(rawWidth: Float): InktableState {
        // 非有限宽度拒入，快照保持不动。
        val finite = !rawWidth.isNaN() && !rawWidth.isInfinite()
        if (!finite) {
            lastMark = InktableMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }

        val oldWidth = state.deskWidth
        val newWidth = rawWidth.coerceIn(DESK_MIN, DESK_MAX)
        val widthClamped = rawWidth < DESK_MIN || rawWidth > DESK_MAX
        val widthChanged = newWidth != oldWidth
        // 判据⑤：案面有器物时，宽度变化才按比例重映射 x。
        val remapped = widthChanged && state.items.isNotEmpty()

        val nextItems: List<TableItem> = if (remapped) {
            state.items.map { item ->
                item.copy(x = (item.x * newWidth / oldWidth).coerceIn(COORD_MIN, COORD_MAX))
            }
        } else {
            state.items
        }

        state = InktableState(items = nextItems, deskWidth = newWidth)
        lastMark = when {
            remapped -> InktableMark.REMAPPED
            widthClamped -> InktableMark.CLAMPED
            else -> InktableMark.PLAIN
        }
        degradedSeen = degradedSeen || widthClamped || remapped
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (widthClamped) 1 else 0,
            remappedCount = stats.remappedCount + if (remapped) 1 else 0,
        )
        refreshStage()
        return state
    }

    private fun onReset(): InktableState {
        state = InktableState(items = emptyList(), deskWidth = DESK_DEFAULT)
        // T2-b：Reset 清降级锁存，回到未设态；累计统计字段保留不清零。
        degradedSeen = false
        lastMark = InktableMark.PLAIN
        refreshStage()
        return state
    }

    /** 按器物有无与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            degradedSeen -> InktableStage.Degraded
            state.items.isEmpty() -> InktableStage.Empty
            else -> InktableStage.Ready
        }
    }

    companion object {
        /** 判据①：案面宽度合法区间（dp）。 */
        const val DESK_MIN: Float = 320f
        const val DESK_MAX: Float = 1600f

        /** 初始案面宽度；复位后回到此默认值。 */
        const val DESK_DEFAULT: Float = 480f

        /** 判据②：归一化坐标合法区间。 */
        const val COORD_MIN: Float = 0f
        const val COORD_MAX: Float = 1f

        /** 判据④：案面器物容量上界。 */
        const val MAX_ITEMS: Int = 6
    }
}
