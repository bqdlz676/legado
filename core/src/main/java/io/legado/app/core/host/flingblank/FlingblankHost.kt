package io.legado.app.core.host.flingblank

import kotlin.math.abs

/**
 * 滚动空态判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未判定前停在 [BlankHostState.Empty]；[BlankEvent.Evaluate] 按优先级判定；
 * - 视口非正、内容负高或超上限归 [BlankKind.Invalid]，落 [BlankHostState.Failed]；
 * - 内容不足一屏落 [BlankHostState.Empty]；速度为 0 落 [BlankHostState.Degraded]；
 * - 文案键与建议为内置固定值，Host 不拼展示文案；非法态除 DataMissing / Reset 外驳回。
 */
class FlingblankHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: BlankHostState = BlankHostState.Empty(BlankSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: FlingBlankMark = FlingBlankMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlingblankStats = FlingblankStats.Empty
        private set

    private var snapshot: BlankSnapshot = BlankSnapshot.Empty

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankHostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Evaluate -> onEvaluate(event)
            is BlankEvent.DataMissing -> onDataMissing(event.reason)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(event: BlankEvent.Evaluate): BlankHostState {
        if (state is BlankHostState.Failed) {
            mark = FlingBlankMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = BlankHostState.Failed(snapshot, "数据缺失态，事件被驳回")
            return state
        }

        val invalid = event.viewportHeight <= 0L ||
            event.contentHeight < 0L ||
            event.contentHeight > MAX_CONTENT ||
            abs(event.velocityPxS) > MAX_VELOCITY

        val kind = when {
            invalid -> BlankKind.Invalid
            event.contentHeight <= event.viewportHeight -> BlankKind.TooShort
            event.velocityPxS == 0 -> BlankKind.ZeroVelocity
            else -> BlankKind.Normal
        }

        snapshot = BlankSnapshot(
            kind = kind,
            copyKey = copyKeyOf(kind),
            suggestions = suggestionsOf(kind),
            reason = reasonOf(kind),
            nowMs = event.nowMs,
        )
        stats = stats.copy(evaluateCount = stats.evaluateCount + 1)

        state = when (kind) {
            BlankKind.Invalid -> {
                mark = FlingBlankMark.INVALID
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                BlankHostState.Failed(snapshot, reasonOf(kind))
            }
            BlankKind.TooShort -> {
                stats = stats.copy(blankCount = stats.blankCount + 1)
                BlankHostState.Empty(snapshot)
            }
            BlankKind.ZeroVelocity -> {
                stats = stats.copy(blankCount = stats.blankCount + 1)
                BlankHostState.Degraded(snapshot, "惯性速度为 0，未起滑")
            }
            BlankKind.Normal -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                BlankHostState.Ready(snapshot)
            }
        }
        return state
    }

    private fun onDataMissing(reason: String): BlankHostState {
        snapshot = BlankSnapshot(
            kind = BlankKind.Invalid,
            copyKey = copyKeyOf(BlankKind.Invalid),
            suggestions = suggestionsOf(BlankKind.Invalid),
            reason = reason,
            nowMs = 0L,
        )
        mark = FlingBlankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        state = BlankHostState.Failed(snapshot, reason)
        return state
    }

    private fun onReset(): BlankHostState {
        snapshot = BlankSnapshot.Empty
        mark = FlingBlankMark.OK
        state = BlankHostState.Empty(snapshot)
        return state
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.TooShort -> "fling.blank.too_short"
        BlankKind.ZeroVelocity -> "fling.blank.zero_velocity"
        BlankKind.Invalid -> "fling.blank.invalid"
        BlankKind.Normal -> ""
    }

    private fun suggestionsOf(kind: BlankKind): List<String> = when (kind) {
        BlankKind.TooShort -> listOf("上下滑动查看全文", "调整排版字号")
        BlankKind.ZeroVelocity -> listOf("轻触屏幕拖动", "快速滑动翻页")
        BlankKind.Invalid -> listOf("检查排版参数", "重新进入阅读页")
        BlankKind.Normal -> emptyList()
    }

    private fun reasonOf(kind: BlankKind): String = when (kind) {
        BlankKind.Invalid -> "尺寸参数非法，无法判定滚动边界"
        BlankKind.TooShort -> "内容不足一屏"
        BlankKind.ZeroVelocity -> "惯性速度为 0"
        BlankKind.Normal -> ""
    }

    private companion object {
        /** 内容高度上限：超出视为非法输入。 */
        const val MAX_CONTENT: Long = 100_000_000L

        /** 速度绝对值上限：超出视为非法输入。 */
        const val MAX_VELOCITY: Int = 1_000_000
    }
}
