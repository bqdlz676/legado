package io.legado.app.core.host.windowpaperblank

// 统计件：折叠历次兜底判定为不可变快照。data class 自带 copy/equals/hashCode，
// 按规程不手写；快照不可变，界面拿到后不会被后续记录改写。

/**
 * 空态兜底统计快照。
 * 七类（含 CLEAN）各计一次数，保留末次类别与消息码，
 * 供自检与界面概览使用，不保存输入历史序列。
 */
data class WindowPaperBlankStats(
    // 累计探测总数
    val totalProbed: Int,
    // 合法直通次数
    val clean: Int,
    // 空格格次数
    val emptyGrid: Int,
    // 零宽次数
    val zeroWidth: Int,
    // 负格数次数
    val negativeCols: Int,
    // 全 NaN 次数
    val allNan: Int,
    // 极巨次数
    val huge: Int,
    // 极微次数
    val tiny: Int,
    // 末次类别展示名；空态为空串
    val lastKindLabel: String,
    // 末次消息码；空态为空串
    val lastMessageCode: String
) {

    /** 返回自身作为快照：data class 不可变，引用即快照。 */
    fun snapshot(): WindowPaperBlankStats = this

    /** 脏输入次数：总数减合法直通。 */
    fun dirtyCount(): Int {
        return totalProbed - clean
    }

    /** 脏输入占比：脏次数 / 总数；无样本返回 0，不抛除零异常。 */
    fun dirtyRatio(): Double {
        return if (totalProbed > 0) dirtyCount().toDouble() / totalProbed else 0.0
    }

    /** 合法直通占比：合法次数 / 总数；无样本返回 0。 */
    fun cleanRatio(): Double {
        return if (totalProbed > 0) clean.toDouble() / totalProbed else 0.0
    }

    /** 按类别取计数：供界面按图例逐项核对分档求和。 */
    fun kindCount(kind: WindowPaperBlankKind): Int {
        return when (kind) {
            WindowPaperBlankKind.CLEAN -> clean
            WindowPaperBlankKind.EMPTY_GRID -> emptyGrid
            WindowPaperBlankKind.ZERO_WIDTH -> zeroWidth
            WindowPaperBlankKind.NEGATIVE_COLS -> negativeCols
            WindowPaperBlankKind.ALL_NAN -> allNan
            WindowPaperBlankKind.HUGE -> huge
            WindowPaperBlankKind.TINY -> tiny
        }
    }

    companion object {
        // 空态基准：计数归零、末类为空串
        val Empty = WindowPaperBlankStats(
            totalProbed = 0,
            clean = 0,
            emptyGrid = 0,
            zeroWidth = 0,
            negativeCols = 0,
            allNan = 0,
            huge = 0,
            tiny = 0,
            lastKindLabel = "",
            lastMessageCode = ""
        )
    }
}

/**
 * 统计折叠器：逐条并入兜底判定结果。
 * 对外只暴露 snapshot()，调用方拿不到可变中间态。
 */
class WindowPaperBlankStatsRecorder {

    // 当前累计位置
    private var current: WindowPaperBlankStats = WindowPaperBlankStats.Empty

    /** 并入一次判定：按类别分列计数，记录末次类别。 */
    fun recordVerdict(verdict: WindowPaperBlankVerdict) {
        val base = current.copy(
            totalProbed = current.totalProbed + 1,
            lastKindLabel = verdict.kind.label,
            lastMessageCode = verdict.messageCode
        )
        current = when (verdict.kind) {
            WindowPaperBlankKind.CLEAN -> base.copy(clean = base.clean + 1)
            WindowPaperBlankKind.EMPTY_GRID -> base.copy(emptyGrid = base.emptyGrid + 1)
            WindowPaperBlankKind.ZERO_WIDTH -> base.copy(zeroWidth = base.zeroWidth + 1)
            WindowPaperBlankKind.NEGATIVE_COLS -> base.copy(negativeCols = base.negativeCols + 1)
            WindowPaperBlankKind.ALL_NAN -> base.copy(allNan = base.allNan + 1)
            WindowPaperBlankKind.HUGE -> base.copy(huge = base.huge + 1)
            WindowPaperBlankKind.TINY -> base.copy(tiny = base.tiny + 1)
        }
    }

    /** 读取当前快照。 */
    fun snapshot(): WindowPaperBlankStats = current.snapshot()

    /** 复位到空态基准。 */
    fun reset() {
        current = WindowPaperBlankStats.Empty
    }
}
