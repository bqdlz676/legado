package io.legado.app.core.host.searchflip

import io.legado.app.core.host.searchflip.FlipEvent
import io.legado.app.core.host.searchflip.FlipStage
import io.legado.app.core.host.searchflip.FlipState
import io.legado.app.core.host.searchflip.SearchflipStats
import io.legado.app.core.host.searchflip.SearchflipStatsRecorder

/**
 * 分页态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：首页正常、末页残页、无结果 / 越界、参数非法
 * 是四种交互分流（整页上屏 vs 残页上屏 + 到底标记 vs 空态回填 vs 错误拦截）。
 */
sealed interface FlipHostState {

    /** 当前页满额，条目齐备。 */
    data class Ready(
        val snapshot: FlipState,
    ) : FlipHostState

    /** 当前页为末页残页；[partial] 恒为 true，[snapshot.isEnd] 亦为 true。 */
    data class Degraded(
        val snapshot: FlipState,
        val partial: Boolean,
    ) : FlipHostState

    /** 结果为空，或游标越过末页；当前页无条目，链路正常。 */
    data class Empty(
        val snapshot: FlipState,
    ) : FlipHostState

    /** 参数非法：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: FlipState,
    ) : FlipHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class FlipMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的分页态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class FlipResult(
    val state: FlipHostState,
    val mark: FlipMark,
    val reasonCode: String,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [FlipHostState] 一一对应。 */
enum class FlipStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索结果分页状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [FlipEvent.Seed] 装载全量结果并复位游标；页大小非正被拦截。
 * - Next 游标按页大小前移；越过末页落 Empty 并计越界；Prev 在首页被拦截。
 * - Goto 负游标被拦截；正游标越过末页落 Empty 并计越界。
 * - 末页条目不足一页落 Degraded 残页态，[FlipState.isEnd] 置 true。
 */
class SearchflipHost {

    private val titles: MutableList<String> = mutableListOf()
    private var pageSize: Int = 0
    private var cursor: Int = 0
    private var invalidReason: String = ""
    private var nowMs: Long = 0L
    private var state: FlipHostState = FlipHostState.Empty(
        FlipState(0, 0, 0, emptyList(), hasMore = false, isEnd = true, nowMs = 0L),
    )
    private val recorder = SearchflipStatsRecorder()

    /** 投递一个分页事件，返回迁移回执。 */
    fun accept(event: FlipEvent): FlipResult {
        recorder.recordEvent()
        return when (event) {
            is FlipEvent.Seed -> onSeed(event.titles, event.pageSize, event.nowMs)
            is FlipEvent.Next -> onNext()
            is FlipEvent.Prev -> onPrev()
            is FlipEvent.Goto -> onGoto(event.cursor)
            is FlipEvent.Clear -> onClear()
            is FlipEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): FlipHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): FlipStage = when (state) {
        is FlipHostState.Ready -> FlipStage.Ready
        is FlipHostState.Degraded -> FlipStage.Degraded
        is FlipHostState.Empty -> FlipStage.Empty
        is FlipHostState.Failed -> FlipStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SearchflipStats = recorder.snapshot()

    private fun onSeed(titlesIn: List<String>, pageSizeIn: Int, nowMsIn: Long): FlipResult {
        if (pageSizeIn <= 0) {
            recorder.recordRejected()
            return FlipResult(state, FlipMark.INVALID, "pageSizeNonPositive")
        }
        titles.clear()
        titles.addAll(titlesIn)
        pageSize = pageSizeIn
        cursor = 0
        invalidReason = ""
        nowMs = nowMsIn
        rebuild()
        return FlipResult(state, FlipMark.OK, "")
    }

    private fun onNext(): FlipResult {
        if (titles.isEmpty() || pageSize <= 0) {
            recorder.recordRejected()
            return FlipResult(state, FlipMark.INVALID, "notSeeded")
        }
        val nextCursor = cursor + pageSize
        if (nextCursor >= titles.size) {
            recorder.recordBoundary()
            cursor = nextCursor
            rebuild()
            return FlipResult(state, FlipMark.OK, "")
        }
        cursor = nextCursor
        recorder.recordNext()
        rebuild()
        return FlipResult(state, FlipMark.OK, "")
    }

    private fun onPrev(): FlipResult {
        if (titles.isEmpty() || pageSize <= 0) {
            recorder.recordRejected()
            return FlipResult(state, FlipMark.INVALID, "notSeeded")
        }
        if (cursor == 0) {
            recorder.recordRejected()
            return FlipResult(state, FlipMark.INVALID, "alreadyFirst")
        }
        cursor = maxOf(0, cursor - pageSize)
        recorder.recordPrev()
        rebuild()
        return FlipResult(state, FlipMark.OK, "")
    }

    private fun onGoto(target: Int): FlipResult {
        if (titles.isEmpty() || pageSize <= 0) {
            recorder.recordRejected()
            return FlipResult(state, FlipMark.INVALID, "notSeeded")
        }
        if (target < 0) {
            recorder.recordRejected()
            return FlipResult(state, FlipMark.INVALID, "negativeCursor")
        }
        cursor = target
        if (cursor >= titles.size) {
            recorder.recordBoundary()
        }
        rebuild()
        return FlipResult(state, FlipMark.OK, "")
    }

    private fun onClear(): FlipResult {
        titles.clear()
        pageSize = 0
        cursor = 0
        invalidReason = ""
        rebuild()
        return FlipResult(state, FlipMark.OK, "")
    }

    private fun onReset(): FlipResult {
        titles.clear()
        pageSize = 0
        cursor = 0
        invalidReason = ""
        rebuild()
        return FlipResult(state, FlipMark.OK, "")
    }

    private fun rebuild() {
        val total = titles.size
        val end = minOf(cursor + pageSize, total)
        val page = when {
            cursor >= total -> emptyList()
            else -> titles.subList(cursor, end)
        }
        val hasMore = end < total
        val isEnd = !hasMore
        val snapshot = FlipState(total, pageSize, cursor, page, hasMore, isEnd, nowMs)
        val next = when {
            invalidReason.isNotEmpty() -> FlipHostState.Failed(invalidReason, snapshot)
            total == 0 -> FlipHostState.Empty(snapshot)
            cursor >= total -> FlipHostState.Empty(snapshot)
            page.isEmpty() -> FlipHostState.Empty(snapshot)
            page.size < pageSize -> FlipHostState.Degraded(snapshot, partial = true)
            else -> FlipHostState.Ready(snapshot)
        }
        if (page.isNotEmpty()) {
            recorder.recordPageServed()
        }
        state = next
    }
}
