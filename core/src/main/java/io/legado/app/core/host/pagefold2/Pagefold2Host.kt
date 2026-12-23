package io.legado.app.core.host.pagefold2

/**
 * 翻页折角几何宿主（纯 JVM，可单测；不读系统钟，时刻由 nowMs 入参）。
 *
 * 几何口径：折角横坐标按进度在页宽上线性落位；折角纵坐标取横坐标的四分之三；
 * 阴影带宽度取横坐标的三分之一。中间量一律走 Long 防溢出；阈值 400 触发翻页。
 */
class Pagefold2Host {

    /** 最近一次折角结果（不可变，外部只读）。 */
    var lastResult: FoldResult = FoldResult.Empty(pageWidth = 0, reasonKey = "fold.initial")
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Pagefold2Stats = Pagefold2Stats.Empty
        private set

    /**
     * 折角入口。
     *
     * @param progress 拖动进度 0–1000，越界夹紧落 Degraded。
     * @param pageWidth 页宽；0 落 Empty，负值落 Failed。
     * @param nowMs 调用时刻毫秒入参，宿主不读取系统时钟。
     */
    fun fold(progress: Int, pageWidth: Int, nowMs: Long): FoldResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = nowMs)
        val result = when {
            pageWidth < 0 -> onFailed(pageWidth, code = 1, reasonKey = "fold.width.negative")
            pageWidth == 0 -> onEmpty(pageWidth)
            progress < FOLD_PROGRESS_MIN || progress > FOLD_PROGRESS_MAX -> onDegraded(progress, pageWidth)
            else -> onReady(progress, pageWidth)
        }
        lastResult = result
        return result
    }

    private fun onReady(progress: Int, pageWidth: Int): FoldResult {
        val geo = geometry(pageWidth, progress)
        val triggered = progress >= FOLD_TRIGGER_THRESHOLD
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            triggeredCount = stats.triggeredCount + if (triggered) 1 else 0,
            sumShadowWidth = stats.sumShadowWidth + geo.shadowWidth.toLong(),
            maxProgress = maxOf(stats.maxProgress, progress),
        )
        return FoldResult.Ready(
            progress = progress,
            foldX = geo.foldX,
            foldY = geo.foldY,
            shadowWidth = geo.shadowWidth,
            triggered = triggered,
        )
    }

    private fun onDegraded(rawProgress: Int, pageWidth: Int): FoldResult {
        val progress = rawProgress.coerceIn(FOLD_PROGRESS_MIN, FOLD_PROGRESS_MAX)
        val clampedBy = if (rawProgress < FOLD_PROGRESS_MIN) {
            FOLD_PROGRESS_MIN - rawProgress
        } else {
            rawProgress - FOLD_PROGRESS_MAX
        }
        val geo = geometry(pageWidth, progress)
        val triggered = progress >= FOLD_TRIGGER_THRESHOLD
        stats = stats.copy(
            degradedCount = stats.degradedCount + 1,
            triggeredCount = stats.triggeredCount + if (triggered) 1 else 0,
            sumShadowWidth = stats.sumShadowWidth + geo.shadowWidth.toLong(),
            maxProgress = maxOf(stats.maxProgress, progress),
        )
        return FoldResult.Degraded(
            rawProgress = rawProgress,
            progress = progress,
            foldX = geo.foldX,
            foldY = geo.foldY,
            shadowWidth = geo.shadowWidth,
            triggered = triggered,
            clampedBy = clampedBy,
        )
    }

    private fun onEmpty(pageWidth: Int): FoldResult {
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        return FoldResult.Empty(pageWidth = pageWidth, reasonKey = "fold.width.zero")
    }

    private fun onFailed(pageWidth: Int, code: Int, reasonKey: String): FoldResult {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        return FoldResult.Failed(pageWidth = pageWidth, code = code, reasonKey = reasonKey)
    }

    /** 整数几何：Long 中间量防溢出；页宽已在上游排除零与负。 */
    private fun geometry(pageWidth: Int, progress: Int): FoldGeo {
        val longX = pageWidth.toLong() * progress / FOLD_PROGRESS_MAX.toLong()
        val foldX = longX.toInt()
        val foldY = (longX * 3L / 4L).toInt()
        val shadowWidth = (longX / 3L).toInt()
        return FoldGeo(foldX = foldX, foldY = foldY, shadowWidth = shadowWidth)
    }

    private data class FoldGeo(
        val foldX: Int,
        val foldY: Int,
        val shadowWidth: Int,
    )
}
