package io.legado.app.core.host.pageblank2

/**
 * 翻页空态归类宿主（纯 JVM，可单测；不读系统钟，时刻由 nowMs 入参）。
 *
 * 三类空态：页宽为零、进度越界、静音且无声源；页宽过窄降级可用；尺寸为负判失败。
 * 判定顺序收口在本宿主，文案键与建议动作成对给出，不返回 null。
 */
class Pageblank2Host {

    /** 最近一次检视结果（不可变，外部只读）。 */
    var lastResult: BlankResult = BlankResult.Failed(code = 0, reasonKey = "blank.initial")
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Pageblank2Stats = Pageblank2Stats.Empty
        private set

    /**
     * 空态检视入口。
     *
     * @param width 页宽；0 落 Empty，负值落 Failed。
     * @param progress 拖动进度；越界落 Empty。
     * @param muted 是否静音。
     * @param sourcePresent 是否存在可用声源。
     * @param nowMs 调用时刻毫秒入参，宿主不读取系统时钟。
     */
    fun inspect(width: Int, progress: Int, muted: Boolean, sourcePresent: Boolean, nowMs: Long): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = nowMs)
        val result = when {
            width < 0 -> onFailed(code = 1, reasonKey = "blank.width.negative")
            width == 0 -> onWidthZero()
            progress < BLANK_PROGRESS_MIN || progress > BLANK_PROGRESS_MAX -> onProgressRange()
            muted && !sourcePresent -> onMutedNoSource()
            width < BLANK_NARROW_WIDTH -> onNarrow(width)
            else -> onReady()
        }
        lastResult = result
        return result
    }

    private fun onReady(): BlankResult {
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return BlankResult.Ready(
            messageKey = "blank.ready.idle",
            suggestion = "按住页角向内侧拖动以翻页",
        )
    }

    private fun onNarrow(width: Int): BlankResult {
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
        return BlankResult.Degraded(
            kind = BlankKind.NARROW,
            messageKey = "blank.narrow",
            suggestion = "页宽过窄（当前 $width 像素），折角已按最小尺寸显示",
        )
    }

    private fun onWidthZero(): BlankResult {
        stats = stats.copy(emptyWidthZero = stats.emptyWidthZero + 1)
        return BlankResult.Empty(
            kind = BlankKind.WIDTH_ZERO,
            messageKey = "blank.width.zero",
            suggestion = "请等待页面布局完成后再拖动翻页",
        )
    }

    private fun onProgressRange(): BlankResult {
        stats = stats.copy(emptyProgress = stats.emptyProgress + 1)
        return BlankResult.Empty(
            kind = BlankKind.PROGRESS_RANGE,
            messageKey = "blank.progress.range",
            suggestion = "拖动进度回到书页范围后再翻页",
        )
    }

    private fun onMutedNoSource(): BlankResult {
        stats = stats.copy(emptyMutedNoSource = stats.emptyMutedNoSource + 1)
        return BlankResult.Empty(
            kind = BlankKind.MUTED_NO_SOURCE,
            messageKey = "blank.muted.no_source",
            suggestion = "已静音且无可用翻页音效，可在设置中恢复音量",
        )
    }

    private fun onFailed(code: Int, reasonKey: String): BlankResult {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        return BlankResult.Failed(code = code, reasonKey = reasonKey)
    }
}
