package io.legado.app.core.host.skeletonspec

import io.legado.app.core.host.skeletonspec.SpecBlock
import io.legado.app.core.host.skeletonspec.SpecEvent
import io.legado.app.core.host.skeletonspec.SpecPageKind
import io.legado.app.core.host.skeletonspec.SpecState
import io.legado.app.core.host.skeletonspec.SkeletonspecStats
import io.legado.app.core.host.skeletonspec.SkeletonspecStatsRecorder

/** 窄屏裁剪时画布宽度低于该值视为非法入参，事件被拦截。 */
private const val MIN_CANVAS_WIDTH: Int = 1

/**
 * 骨架规格显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：已装配、窄屏被裁剪、尚未装配、未知类型码是
 * 四种分流，视觉层必须按态区分；空列表不能表达"装配失败"。
 */
sealed interface SpecHostState {

    /** 块列表齐备，可直接渲染。 */
    data class Ready(
        val snapshot: SpecState,
    ) : SpecHostState

    /** 窄屏裁剪后仍有块生效；[dropped] 为被裁掉的块数。 */
    data class Degraded(
        val snapshot: SpecState,
        val dropped: Int,
    ) : SpecHostState

    /** 空闲态：尚未装配任何规格。 */
    data class Empty(
        val snapshot: SpecState,
    ) : SpecHostState

    /** 未知类型码：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: SpecState,
    ) : SpecHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class SpecMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的规格态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class SpecResult(
    val state: SpecHostState,
    val mark: SpecMark,
    val reasonCode: String,
)

/** 宿主显式状态枚举，供视觉层按态分流；与 [SpecHostState] 一一对应。 */
enum class SpecStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 骨架规格装配状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [SpecEvent.Configure] 按类型取固定块列表与统一圆角；重复装配重置裁剪记录。
 * - [SpecEvent.ConfigureRaw] 识别登记码；未登记码进入 Failed 并计 rejected。
 * - [SpecEvent.Narrow] 裁掉 x+w 超出画布宽度的块；宽度非法被拦截；裁掉块落 Degraded。
 * - [SpecEvent.Reset] 复位且统计不清零。
 */
class SkeletonspecHost {

    private var kindCode: String = ""
    private var cornerRadius: Int = 0
    private var blocks: List<SpecBlock> = emptyList()
    private var nowMs: Long = 0L
    private var dropped: Int = 0
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: SpecHostState = SpecHostState.Empty(
        SpecState("", 0, 0, emptyList(), 0L),
    )
    private val recorder = SkeletonspecStatsRecorder()

    /** 投递一个规格事件，返回迁移回执。 */
    fun accept(event: SpecEvent): SpecResult {
        recorder.recordEvent()
        return when (event) {
            is SpecEvent.Configure -> onConfigure(event.kind, event.nowMs)
            is SpecEvent.ConfigureRaw -> onConfigureRaw(event.code, event.nowMs)
            is SpecEvent.Narrow -> onNarrow(event.width, event.nowMs)
            is SpecEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): SpecHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): SpecStage = when (state) {
        is SpecHostState.Ready -> SpecStage.Ready
        is SpecHostState.Degraded -> SpecStage.Degraded
        is SpecHostState.Empty -> SpecStage.Empty
        is SpecHostState.Failed -> SpecStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SkeletonspecStats = recorder.snapshot()

    private fun onConfigure(kind: SpecPageKind, nowMsIn: Long): SpecResult {
        val layout = layoutFor(kind)
        kindCode = codeFor(kind)
        cornerRadius = layout.cornerRadius
        blocks = layout.blocks
        nowMs = nowMsIn
        dropped = 0
        failed = false
        failureCode = ""
        recordKind(kind)
        rebuild()
        return SpecResult(state, SpecMark.OK, "")
    }

    private fun onConfigureRaw(code: String, nowMs: Long): SpecResult {
        val normalized = code.trim()
        val kind = when (normalized) {
            "detail" -> SpecPageKind.Detail
            "shelf" -> SpecPageKind.Shelf
            "search" -> SpecPageKind.Search
            else -> null
        }
        if (kind == null) {
            recorder.recordRejected()
            failed = true
            failureCode = normalized
            rebuild()
            return SpecResult(state, SpecMark.INVALID, "unknownKind")
        }
        return onConfigure(kind, nowMs)
    }

    private fun onNarrow(width: Int, nowMsIn: Long): SpecResult {
        if (width < MIN_CANVAS_WIDTH) {
            recorder.recordRejected()
            return SpecResult(state, SpecMark.INVALID, "widthOutOfRange")
        }
        if (blocks.isEmpty()) {
            recorder.recordRejected()
            return SpecResult(state, SpecMark.INVALID, "notConfigured")
        }
        val kept = blocks.filter { it.x + it.w <= width }
        dropped = blocks.size - kept.size
        blocks = kept
        nowMs = nowMsIn
        if (dropped > 0) {
            recorder.recordNarrowed()
        }
        rebuild()
        return SpecResult(state, SpecMark.OK, "")
    }

    private fun onReset(): SpecResult {
        kindCode = ""
        cornerRadius = 0
        blocks = emptyList()
        dropped = 0
        failed = false
        failureCode = ""
        rebuild()
        return SpecResult(state, SpecMark.OK, "")
    }

    private fun layoutFor(kind: SpecPageKind): SpecLayout = when (kind) {
        SpecPageKind.Detail -> detailLayout()
        SpecPageKind.Shelf -> shelfLayout()
        SpecPageKind.Search -> searchLayout()
    }

    private fun detailLayout(): SpecLayout = SpecLayout(
        cornerRadius = 12,
        blocks = listOf(
            SpecBlock(0, 0, 120, 160, 12),
            SpecBlock(136, 8, 184, 24, 8),
            SpecBlock(136, 44, 120, 16, 8),
            SpecBlock(136, 72, 80, 16, 8),
            SpecBlock(0, 176, 312, 72, 8),
            SpecBlock(0, 260, 200, 20, 10),
        ),
    )

    private fun shelfLayout(): SpecLayout = SpecLayout(
        cornerRadius = 10,
        blocks = listOf(
            SpecBlock(0, 0, 96, 128, 10),
            SpecBlock(108, 0, 96, 128, 10),
            SpecBlock(216, 0, 96, 128, 10),
            SpecBlock(0, 136, 96, 16, 6),
            SpecBlock(108, 136, 96, 16, 6),
            SpecBlock(216, 136, 96, 16, 6),
            SpecBlock(0, 168, 96, 128, 10),
            SpecBlock(108, 168, 96, 128, 10),
            SpecBlock(216, 168, 96, 128, 10),
        ),
    )

    private fun searchLayout(): SpecLayout = SpecLayout(
        cornerRadius = 10,
        blocks = listOf(
            SpecBlock(0, 0, 200, 32, 16),
            SpecBlock(0, 48, 312, 64, 10),
            SpecBlock(0, 124, 312, 64, 10),
            SpecBlock(0, 200, 312, 64, 10),
            SpecBlock(0, 276, 312, 64, 10),
        ),
    )

    private fun codeFor(kind: SpecPageKind): String = when (kind) {
        SpecPageKind.Detail -> "detail"
        SpecPageKind.Shelf -> "shelf"
        SpecPageKind.Search -> "search"
    }

    private fun recordKind(kind: SpecPageKind) {
        when (kind) {
            SpecPageKind.Detail -> recorder.recordDetail()
            SpecPageKind.Shelf -> recorder.recordShelf()
            SpecPageKind.Search -> recorder.recordSearch()
        }
    }

    private fun rebuild() {
        val snapshot = SpecState(kindCode, blocks.size, cornerRadius, blocks, nowMs)
        val next = when {
            failed -> SpecHostState.Failed(failureCode, snapshot)
            kindCode.isEmpty() -> SpecHostState.Empty(snapshot)
            dropped > 0 -> SpecHostState.Degraded(snapshot, dropped)
            else -> SpecHostState.Ready(snapshot)
        }
        state = next
    }
}

/** 一份固定页面布局：统一圆角 + 块列表。 */
private data class SpecLayout(
    val cornerRadius: Int,
    val blocks: List<SpecBlock>,
)
