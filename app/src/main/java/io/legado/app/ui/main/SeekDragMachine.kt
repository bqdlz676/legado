package io.legado.app.ui.main

import kotlin.math.abs

/**
 * 进度条拖拽定位归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 换算：按章节权重把夹取后的总比例扫过累计权重区间，落章节下标；章内比例 =
 *    区间内位置 / 该章权重份额；
 *  - 越界：总比例先夹到 [0, 1] 并以 [SeekClampReport] 回报方向，禁静默夹取；
 *    NaN / ±Inf 不可夹取，显式拒绝；
 *  - 吸附：章内比例距章首 ≤ [SeekDragState.SNAP_TOLERANCE] 吸附 HEAD，距章尾
 *    ≤ 容差吸附 TAIL，容差之外落普通定位态；
 *  - 拒绝：章节数 0、权重全 0、比例非有限值，状态不做静默降级；
 *  - 防抖：相邻两次上报总比例之差 < [SeekDragState.MIN_DRAG_STEP] 时保持上一状态
 *    （临界相等放行）；
 *  - 确定性：同输入两次归约结果逐位一致；无 IO、无 clock、无随机、不依赖 hash 序，
 *    入参不改写。
 */
object SeekDragMachine {

    /** 防抖比较数值余量：吸收步长临界值上的浮点末位抖动。 */
    private const val DEBOUNCE_EPSILON: Double = 1e-9

    /**
     * 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。
     */
    fun reduce(state: SeekDragState, event: SeekDragEvent): SeekDragState = when (event) {
        is SeekDragEvent.DragStart -> start(state, event)
        is SeekDragEvent.DragUpdate -> update(state, event)
        is SeekDragEvent.DragRelease -> release(state, event)
        SeekDragEvent.DragCancel -> SeekDragState.Idle
    }

    /**
     * 顺序归约一串事件：被拒绝的事件按规则落拒绝态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(
        initial: SeekDragState,
        events: List<SeekDragEvent>,
    ): SeekDragState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    /** 按下：先校验章节表与比例有限性，通过后进拖拽中态。 */
    private fun start(
        state: SeekDragState,
        event: SeekDragEvent.DragStart,
    ): SeekDragState {
        validateChapterTable(event.chapters)?.let { return reject(it, state) }
        if (!event.totalRatio.isFinite()) return reject(SeekRejectReason.RATIO_NOT_FINITE, state)
        return SeekDragState.Dragging(event.totalRatio)
    }

    /**
     * 滑动更新：校验后按步长防抖——与上一态持有的比例差小于最小步长则原样保持，
     * 否则刷新拖拽中比例。
     */
    private fun update(
        state: SeekDragState,
        event: SeekDragEvent.DragUpdate,
    ): SeekDragState {
        validateChapterTable(event.chapters)?.let { return reject(it, state) }
        if (!event.totalRatio.isFinite()) return reject(SeekRejectReason.RATIO_NOT_FINITE, state)

        val previous = currentRatio(state)
        val step = SeekDragState.MIN_DRAG_STEP
        // 防抖阈值留 1e-9 数值余量：与步长临界相等（含浮点末位抖动）按放行处理，
        // 只有明显小于步长的微抖才保留上一态。
        if (previous != null && abs(event.totalRatio - previous) < step - DEBOUNCE_EPSILON) {
            // 防抖：微抖不刷新定位，上一态原样保留。
            return state
        }
        return SeekDragState.Dragging(event.totalRatio)
    }

    /**
     * 松手定位：校验 → 夹取总比例并回报 → 按权重命中章节与章内比例 → 容差内吸附首尾。
     */
    private fun release(
        state: SeekDragState,
        event: SeekDragEvent.DragRelease,
    ): SeekDragState {
        validateChapterTable(event.chapters)?.let { return reject(it, state) }
        if (!event.totalRatio.isFinite()) return reject(SeekRejectReason.RATIO_NOT_FINITE, state)

        val clamp = clampRatio(event.totalRatio)
        val hit = locate(clamp.clamped, event.chapters)
        val boundary = boundaryOf(hit.chapterRatio)
        return if (boundary != null) {
            SeekDragState.Snapped(
                chapterIndex = hit.index,
                boundary = boundary,
                totalRatio = clamp.clamped,
                clamp = clamp,
            )
        } else {
            SeekDragState.Located(
                chapterIndex = hit.index,
                chapterRatio = hit.chapterRatio,
                totalRatio = clamp.clamped,
                clamp = clamp,
            )
        }
    }

    /**
     * 章节表校验：空表先判章节数 0；权重全部非正 / 非有限判权重全 0；任一不过显式拒绝。
     */
    private fun validateChapterTable(chapters: List<SeekChapter>): SeekRejectReason? {
        if (chapters.isEmpty()) return SeekRejectReason.CHAPTER_COUNT_ZERO
        if (chapters.all { safeWeight(it.weight) <= 0.0 }) return SeekRejectReason.ALL_WEIGHTS_ZERO
        return null
    }

    /** 权重归一：非有限 / 负值按 0 计，避免 NaN 污染累计区间换算。 */
    private fun safeWeight(weight: Double): Double =
        if (weight.isFinite() && weight > 0.0) weight else 0.0

    /** 夹取总比例到 [0, 1]：越界方向随回报留痕，未越界方向为 [SeekClampReason.NONE]。 */
    private fun clampRatio(ratio: Double): SeekClampReport = when {
        ratio < 0.0 -> SeekClampReport(ratio, 0.0, SeekClampReason.BELOW_ZERO)
        ratio > 1.0 -> SeekClampReport(ratio, 1.0, SeekClampReason.ABOVE_ONE)
        else -> SeekClampReport(ratio, ratio, SeekClampReason.NONE)
    }

    /**
     * 按累计权重区间命中章节：扫到首个累计份额覆盖夹取后比例的章节；章内比例为该章
     * 份额内的局部位置，夹到 [0, 1]。比例落在末章区间尾部时归末章。
     */
    private fun locate(ratio: Double, chapters: List<SeekChapter>): LocatedHit {
        val total = chapters.sumOf { safeWeight(it.weight) }
        var acc = 0.0
        chapters.forEachIndexed { i, chapter ->
            val share = safeWeight(chapter.weight) / total
            val nextAcc = acc + share
            val isLast = i == chapters.lastIndex
            if (ratio < nextAcc || (isLast && ratio >= acc)) {
                val local = if (share <= 0.0) {
                    0.0
                } else {
                    ((ratio - acc) / share).coerceIn(0.0, 1.0)
                }
                return LocatedHit(i, local)
            }
            acc = nextAcc
        }
        // 不可达：校验已保证章节非空且总权重 > 0。
        return LocatedHit(chapters.lastIndex, 1.0)
    }

    /** 吸附判定：章内比例贴近首 / 尾容差内返回对应方向，否则 null。 */
    private fun boundaryOf(chapterRatio: Double): SnapBoundary? = when {
        chapterRatio <= SeekDragState.SNAP_TOLERANCE -> SnapBoundary.HEAD
        chapterRatio >= 1.0 - SeekDragState.SNAP_TOLERANCE -> SnapBoundary.TAIL
        else -> null
    }

    /**
     * 取当前态持有的总比例：拖拽中 / 已定位 / 已吸附各留比例；无在拖 / 拒绝态返回 null，
     * 防抖基准不把拒绝前位置当现役位置。
     */
    private fun currentRatio(state: SeekDragState): Double? = when (state) {
        is SeekDragState.Dragging -> state.totalRatio
        is SeekDragState.Located -> state.totalRatio
        is SeekDragState.Snapped -> state.totalRatio
        is SeekDragState.Idle,
        is SeekDragState.Rejected -> null
    }

    /** 拒绝态构造：原因码 + 拒绝前快照原样保留。 */
    private fun reject(
        reason: SeekRejectReason,
        stateBefore: SeekDragState,
    ): SeekDragState.Rejected = SeekDragState.Rejected(reason, stateBefore)

    /** 命中章节内部结构：归约器私有，不外露给宿主。 */
    private data class LocatedHit(
        val index: Int,
        val chapterRatio: Double,
    )
}
