package io.legado.app.core.host.coverfit

import kotlin.math.min

/**
 * 书封裁切状态机迁移器（纯 JVM，纯整数算法；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - COVER 按宽高比裁掉较长一边，矩形水平 / 垂直居中（判据①）；
 * - 裁出的宽高钳在 [MIN_SIDE, 源图对应边] 内，越界即脏数据（判据②）；
 * - 缩放比 = 目标框边 × 1000 / 裁切边，整数向下取整（判据③）；
 * - 缩放比 > PER_MILLE 记放大，计入 upscaleCount（判据④）；
 * - 任一边非正或超 MAX_SIDE 直接判 Failed，不参与裁切（判据⑤）；
 * - 四态收口：Ready / Degraded（发生过放大）/ Empty（尚无查询）/ Failed（判据⑥）。
 *
 * 边界兜底：CONTAIN 永远取宽高两个缩放比的较小值；重复查询覆盖上一轮结论，统计只增不减。
 */
class CoverfitHost {

    var state: FitState = FitState.Empty
        private set

    var stage: CoverfitStage = CoverfitStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: CoverfitMark = CoverfitMark.PLAIN
        private set

    var stats: CoverfitStats = CoverfitStats.Empty
        private set

    private var lastResult: CropResult? = null

    /** 放大降级标记：一旦出现过放大拉伸，后续常规事件不抹掉 Degraded 记载。 */
    private var degradedSeen: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CoverfitEvent): FitState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CoverfitEvent.Fit -> onFit(event.query)
            is CoverfitEvent.Reset -> onReset()
        }
    }

    private fun onFit(query: CropQuery): FitState {
        if (!validSide(query.srcW) || !validSide(query.srcH) ||
            !validSide(query.boxW) || !validSide(query.boxH)
        ) {
            fail("边长非法：src=${query.srcW}x${query.srcH}, box=${query.boxW}x${query.boxH}")
            return publish(query.nowMs)
        }
        val result = when (query.mode) {
            FitMode.Cover -> cropCover(query)
            FitMode.Contain -> fitContain(query)
        }
        if (result.rect.w < MIN_SIDE || result.rect.h < MIN_SIDE ||
            result.rect.w > query.srcW || result.rect.h > query.srcH
        ) {
            fail("裁切矩形越界：${result.rect}")
            return publish(query.nowMs)
        }
        lastResult = result
        if (result.upscaled) {
            degradedSeen = true
            stats = stats.copy(upscaleCount = stats.upscaleCount + 1)
        }
        when (query.mode) {
            FitMode.Cover -> stats = stats.copy(coverCount = stats.coverCount + 1)
            FitMode.Contain -> stats = stats.copy(containCount = stats.containCount + 1)
        }
        lastMark = if (query.mode == FitMode.Cover) CoverfitMark.COVER else CoverfitMark.CONTAIN
        stage = when {
            result.upscaled -> CoverfitStage.Degraded
            degradedSeen -> CoverfitStage.Degraded
            else -> CoverfitStage.Ready
        }
        reason = ""
        return publish(query.nowMs)
    }

    /** COVER：裁出与目标框同宽高比的最大居中矩形。 */
    private fun cropCover(query: CropQuery): CropResult {
        val wide = query.srcW.toLong() * query.boxH > query.srcH.toLong() * query.boxW
        val cropW: Int
        val cropH: Int
        if (wide) {
            cropH = query.srcH
            cropW = (query.srcH.toLong() * query.boxW / query.boxH).toInt()
        } else {
            cropW = query.srcW
            cropH = (query.srcW.toLong() * query.boxH / query.boxW).toInt()
        }
        val clampedW = cropW.coerceIn(MIN_SIDE, query.srcW)
        val clampedH = cropH.coerceIn(MIN_SIDE, query.srcH)
        val x = (query.srcW - clampedW) / 2
        val y = (query.srcH - clampedH) / 2
        val rect = CropRect(x = x, y = y, w = clampedW, h = clampedH)
        val scale = query.boxW * PER_MILLE / clampedW
        return CropResult(rect = rect, scalePerMille = scale, upscaled = scale > PER_MILLE)
    }

    /** CONTAIN：整图不裁，取宽高两个缩放比的较小值，保证完整装入。 */
    private fun fitContain(query: CropQuery): CropResult {
        val scaleW = query.boxW * PER_MILLE / query.srcW
        val scaleH = query.boxH * PER_MILLE / query.srcH
        val scale = min(scaleW, scaleH)
        val rect = CropRect(x = 0, y = 0, w = query.srcW, h = query.srcH)
        return CropResult(rect = rect, scalePerMille = scale, upscaled = scale > PER_MILLE)
    }

    private fun onReset(): FitState {
        lastResult = null
        reason = ""
        stage = CoverfitStage.Empty
        lastMark = CoverfitMark.EMPTY
        return publish(0L)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = CoverfitStage.Failed
        lastMark = CoverfitMark.FAILED
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(nowMs: Long): FitState {
        state = FitState(lastResult, nowMs)
        return state
    }

    private companion object {
        fun validSide(side: Int): Boolean = side in MIN_SIDE..MAX_SIDE
    }
}
