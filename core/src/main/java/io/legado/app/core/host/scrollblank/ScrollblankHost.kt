package io.legado.app.core.host.scrollblank

/**
 * 卷轴空态判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未判定前停在 [BlankHostState.Empty]；[BlankEvent.Inspect] 按优先级判定；
 * - 轴径非正落 [BlankHostState.Failed]；总长非正落 [BlankHostState.Empty]；
 * - 已展长超过总长（或为负）落 [BlankHostState.Degraded]；
 * - 文案键与建议为内置固定值，Host 不拼展示文案；非法态除 DataMissing / Reset 外驳回。
 */
class ScrollblankHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: BlankHostState = BlankHostState.Empty(BlankSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: BlankMark = BlankMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScrollblankStats = ScrollblankStats.Empty
        private set

    private var snapshot: BlankSnapshot = BlankSnapshot.Empty

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankHostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            is BlankEvent.DataMissing -> onDataMissing(event.reason)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(event: BlankEvent.Inspect): BlankHostState {
        if (state is BlankHostState.Failed) {
            mark = BlankMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = BlankHostState.Failed(snapshot, "数据缺失态，事件被驳回")
            return state
        }

        val axleInvalid = event.axleDiameter <= 0
        val zeroTotal = event.totalLen <= 0L
        val overUnrolled = event.unrolledLen > event.totalLen || event.unrolledLen < 0L

        val kind = when {
            axleInvalid -> BlankKind.AxleInvalid
            zeroTotal -> BlankKind.ZeroTotal
            overUnrolled -> BlankKind.OverUnrolled
            else -> BlankKind.Normal
        }

        snapshot = BlankSnapshot(
            kind = kind,
            totalLen = event.totalLen,
            unrolledLen = event.unrolledLen,
            axleDiameter = event.axleDiameter,
            copyKey = copyKeyOf(kind),
            suggestions = suggestionsOf(kind),
            reason = reasonOf(kind),
            nowMs = event.nowMs,
        )
        stats = stats.copy(inspectCount = stats.inspectCount + 1)

        state = when (kind) {
            BlankKind.AxleInvalid -> {
                mark = BlankMark.INVALID
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                BlankHostState.Failed(snapshot, reasonOf(kind))
            }
            BlankKind.ZeroTotal -> {
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                BlankHostState.Empty(snapshot)
            }
            BlankKind.OverUnrolled -> {
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                BlankHostState.Degraded(snapshot, "展开进度越过卷轴末端")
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
            kind = BlankKind.AxleInvalid,
            totalLen = 0L,
            unrolledLen = 0L,
            axleDiameter = 0,
            copyKey = copyKeyOf(BlankKind.AxleInvalid),
            suggestions = suggestionsOf(BlankKind.AxleInvalid),
            reason = reason,
            nowMs = 0L,
        )
        mark = BlankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        state = BlankHostState.Failed(snapshot, reason)
        return state
    }

    private fun onReset(): BlankHostState {
        snapshot = BlankSnapshot.Empty
        mark = BlankMark.OK
        state = BlankHostState.Empty(snapshot)
        return state
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.ZeroTotal -> "scroll.blank.zero_total"
        BlankKind.AxleInvalid -> "scroll.blank.axle_invalid"
        BlankKind.OverUnrolled -> "scroll.blank.over_unrolled"
        BlankKind.Normal -> ""
    }

    private fun suggestionsOf(kind: BlankKind): List<String> = when (kind) {
        BlankKind.ZeroTotal -> listOf("载入卷轴内容", "检查书源解析")
        BlankKind.AxleInvalid -> listOf("检查卷轴轴径参数", "重新进入阅读页")
        BlankKind.OverUnrolled -> listOf("回退展开进度", "同步阅读位置")
        BlankKind.Normal -> emptyList()
    }

    private fun reasonOf(kind: BlankKind): String = when (kind) {
        BlankKind.ZeroTotal -> "卷轴总长为零，没有可展开内容"
        BlankKind.AxleInvalid -> "轴径参数非法，无法换算收展圈数"
        BlankKind.OverUnrolled -> "已展长超过总长"
        BlankKind.Normal -> ""
    }
}
