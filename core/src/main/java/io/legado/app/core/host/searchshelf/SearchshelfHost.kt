package io.legado.app.core.host.searchshelf

import io.legado.app.core.host.searchshelf.ShelfAssign
import io.legado.app.core.host.searchshelf.ShelfEvent
import io.legado.app.core.host.searchshelf.ShelfHit
import io.legado.app.core.host.searchshelf.ShelfPlacement
import io.legado.app.core.host.searchshelf.ShelfStage
import io.legado.app.core.host.searchshelf.ShelfState
import io.legado.app.core.host.searchshelf.SearchshelfStats
import io.legado.app.core.host.searchshelf.SearchshelfStatsRecorder

/**
 * 归架态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：全部在架、部分待导入、无命中、布局非法
 * 是四种交互分流（坐标直出 vs 坐标 + 导入引导 vs 空态回填 vs 错误拦截）。
 */
sealed interface ShelfHostState {

    /** 命中书全部在架，坐标齐备。 */
    data class Ready(
        val snapshot: ShelfState,
    ) : ShelfHostState

    /** 存在未在架命中；[pendingIds] 给出需先导入的 bookId 序列。 */
    data class Degraded(
        val snapshot: ShelfState,
        val pendingIds: List<String>,
    ) : ShelfHostState

    /** 尚无命中；坐标清单为空，链路正常。 */
    data class Empty(
        val snapshot: ShelfState,
    ) : ShelfHostState

    /** 布局非法：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: ShelfState,
    ) : ShelfHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class ShelfMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的归架态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class ShelfResult(
    val state: ShelfHostState,
    val mark: ShelfMark,
    val reasonCode: String,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [ShelfHostState] 一一对应。 */
enum class ShelfStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索结果归架状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [ShelfEvent.Layout] 设定列数；非正整数被拦截。
 * - [ShelfEvent.Place] 按入架顺序建 bookId → 下标映射；重复 bookId 计重复并保留首次下标。
 * - [ShelfEvent.Hit] 逐条对账：在架给行 = 下标 / 列数、列 = 下标 % 列数；未在架给 -1 坐标与导入标记。
 * - 全部在架落 Ready；存在待导入落 Degraded；无命中落 Empty。
 */
class SearchshelfHost {

    private var columns: Int = 0
    private val placements: MutableList<ShelfPlacement> = mutableListOf()
    private val indexByBook: MutableMap<String, Int> = mutableMapOf()
    private val hits: MutableList<ShelfHit> = mutableListOf()
    private val assignments: MutableList<ShelfAssign> = mutableListOf()
    private var invalidReason: String = ""
    private var state: ShelfHostState = ShelfHostState.Empty(
        ShelfState(0, emptyList(), 0, 0),
    )
    private val recorder = SearchshelfStatsRecorder()

    /**
     * 投递一个归架事件，返回迁移回执。
     * 为什么事件收口在这一个入口：列数校验、bookId 下标映射与行列对账只此一处改内部归架，
     * 外部不就地推坐标，保证 Ready/Degraded/Empty/Failed 四态迁移与归架口径一致。
     */
    fun accept(event: ShelfEvent): ShelfResult {
        recorder.recordEvent()
        return when (event) {
            is ShelfEvent.Layout -> onLayout(event.columns)
            is ShelfEvent.Place -> onPlace(event.placements)
            is ShelfEvent.Hit -> onHit(event.hits)
            is ShelfEvent.Clear -> onClear()
            is ShelfEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): ShelfHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): ShelfStage = when (state) {
        is ShelfHostState.Ready -> ShelfStage.Ready
        is ShelfHostState.Degraded -> ShelfStage.Degraded
        is ShelfHostState.Empty -> ShelfStage.Empty
        is ShelfHostState.Failed -> ShelfStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SearchshelfStats = recorder.snapshot()

    private fun onLayout(columnsIn: Int): ShelfResult {
        if (columnsIn <= 0) {
            recorder.recordRejected()
            return ShelfResult(state, ShelfMark.INVALID, "columnsNonPositive")
        }
        columns = columnsIn
        rebuildAssignments()
        rebuild()
        return ShelfResult(state, ShelfMark.OK, "")
    }

    private fun onPlace(list: List<ShelfPlacement>): ShelfResult {
        if (columns <= 0) {
            recorder.recordRejected()
            return ShelfResult(state, ShelfMark.INVALID, "layoutMissing")
        }
        placements.clear()
        indexByBook.clear()
        for (placement in list) {
            val index = placements.size
            if (indexByBook.containsKey(placement.bookId)) {
                recorder.recordDuplicate()
            } else {
                indexByBook[placement.bookId] = index
            }
            placements.add(placement)
        }
        rebuildAssignments()
        rebuild()
        return ShelfResult(state, ShelfMark.OK, "")
    }

    private fun onHit(list: List<ShelfHit>): ShelfResult {
        if (columns <= 0) {
            recorder.recordRejected()
            return ShelfResult(state, ShelfMark.INVALID, "layoutMissing")
        }
        hits.clear()
        hits.addAll(list)
        rebuildAssignments()
        for (assign in assignments) {
            if (assign.mounted) {
                recorder.recordMounted()
            } else {
                recorder.recordPending()
            }
        }
        rebuild()
        return ShelfResult(state, ShelfMark.OK, "")
    }

    private fun onClear(): ShelfResult {
        columns = 0
        placements.clear()
        indexByBook.clear()
        hits.clear()
        assignments.clear()
        invalidReason = ""
        rebuild()
        return ShelfResult(state, ShelfMark.OK, "")
    }

    private fun onReset(): ShelfResult {
        columns = 0
        placements.clear()
        indexByBook.clear()
        hits.clear()
        assignments.clear()
        invalidReason = ""
        rebuild()
        return ShelfResult(state, ShelfMark.OK, "")
    }

    private fun rebuildAssignments() {
        assignments.clear()
        for (hit in hits) {
            val index = indexByBook[hit.bookId]
            if (index != null && columns > 0) {
                val row = index / columns
                val col = index % columns
                assignments.add(
                    ShelfAssign(hit.bookId, hit.title, row, col, mounted = true, needImport = false),
                )
            } else {
                assignments.add(
                    ShelfAssign(hit.bookId, hit.title, row = -1, col = -1, mounted = false, needImport = true),
                )
            }
        }
    }

    private fun rebuild() {
        val mountedCount = assignments.count { it.mounted }
        val pendingCount = assignments.size - mountedCount
        val snapshot = ShelfState(columns, assignments.toList(), mountedCount, pendingCount)
        val next = when {
            invalidReason.isNotEmpty() -> ShelfHostState.Failed(invalidReason, snapshot)
            assignments.isEmpty() -> ShelfHostState.Empty(snapshot)
            pendingCount == 0 -> ShelfHostState.Ready(snapshot)
            else -> ShelfHostState.Degraded(
                snapshot,
                assignments.filter { !it.mounted }.map { it.bookId },
            )
        }
        state = next
    }
}
