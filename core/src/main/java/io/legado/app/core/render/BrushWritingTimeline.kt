package io.legado.app.core.render

/**
 * 毛笔书写笔顺动画时间轴（纯 JVM，零绘制依赖）。
 *
 * 归属理由：本文件只做「一组笔画的几何 → 起止时刻 / 笔间停顿 / 整体时长 / 逐帧可见笔画
 * 与笔画内进度」的编排与求解；不碰 Canvas 描边、墨色辉光、Compose 动画驱动与帧时钟采集
 * （那些归视觉层另单）。core 侧不 import `android.*` 与 `io.legado.app.ui.*`，可被纯 JVM
 * 单测逐点钉死，同输入两次求解逐位相等。
 *
 * 〔编排口径〕输入按书写顺序给定每笔的路径点数、笔锋宽剖面引用（见 [InkStrokeProfile]）
 * 与显式起 / 止时刻（秒）；时间轴据此推算笔间停顿（下一笔起笔 − 上一笔止笔）与整体时长。
 * 〔进度口径〕对外只暴露归一化进度 t ∈ [0,1]：t=0 未落笔，t=1 全部写完；越界进度夹取到
 * 端点，不抛异常。〔方向口径〕FORWARD 顺写、BACKWARD 倒放；倒放把进度镜像到时间轴另一端，
 * 活动笔画内进度同步镜像。
 *
 * 边界口径（禁 null 兜底、禁裸抛，非法输入进 sealed 结果）：零笔画 / 点数 <2 落
 * [BrushTimelineState.InsufficientData]；时长非正 / 非有限 / 间隔为负 / 重复时间戳 /
 * 总时长为零落 [BrushTimelineState.Rejected]；正常编排后逐帧求解落 [BrushTimelineState.Frame]，
 * 显式暂停落 [BrushTimelineState.Paused]。
 */
object BrushWritingTimeline {

    /**
     * 播放方向：与书种、排版方向解耦；FORWARD 顺写朝 t=1 推进，BACKWARD 倒放朝 t=0 回退，
     * NEUTRAL 仅作缺省占位，求解时按 FORWARD 处理。
     */
    enum class PlaybackDirection {
        /** 顺写：进度 0 → 1，时间轴自起笔走向收笔。 */
        FORWARD,

        /** 倒放：进度 0 → 1 对应时间轴自收笔退回起笔。 */
        BACKWARD,

        /** 中性：方向未定；求解按 FORWARD 口径，避免出现未定义分支。 */
        NEUTRAL,
    }

    /**
     * 一笔的编排输入（不可变；坐标系与时间单位由接线层约定，内核不解释像素 / 真实帧率）。
     *
     * @param pointCount 路径采样点数；<2 无法成笔，编排前即判数据不足。
     * @param profile 笔锋宽剖面引用；null 表示剖面尚未由 [InkStrokeProfile] 推演，
     * 时间轴只读引用不读几何，故允许暂缺，不阻断编排。
     * @param startSeconds 本笔起笔时刻（秒，相对时间轴零点）；必须有限且早于止笔时刻。
     * @param endSeconds 本笔止笔时刻（秒）；必须有限且晚于起笔时刻。
     */
    data class BrushStrokeInput(
        val pointCount: Int,
        val profile: InkStrokeProfileSnapshot?,
        val startSeconds: Double,
        val endSeconds: Double,
    )

    /** 编排后一笔的只读快照：下标回指书写顺序，附笔间停顿时长（末笔停顿记 0）。 */
    data class ScheduledStroke(
        val index: Int,
        val pointCount: Int,
        val profile: InkStrokeProfileSnapshot?,
        val startSeconds: Double,
        val endSeconds: Double,
        val pauseAfterSeconds: Double,
    )

    /**
     * 时间轴编排 / 求解四态 sealed；禁 null、禁裸抛，每个边界态都带可读理由。
     * [Frame] 逐帧活动快照；[Paused] 显式暂停在归一化进度；[Rejected] 规格外输入；
     * [InsufficientData] 输入合法但信息量不足以成轴。
     */
    sealed class BrushTimelineState {

        /**
         * 逐帧快照：当前已显笔画数（已写完 + 正在写的一笔）、活动笔画内进度 ∈ [0,1]、
         * 是否已写到时间轴终点。无活动笔画（笔间停顿 / 未落笔）时 [innerProgress] 为 0。
         */
        data class Frame(
            val strokesShown: Int,
            val innerProgress: Double,
            val finished: Boolean,
        ) : BrushTimelineState()

        /** 暂停态：停在归一化进度 [at]（已夹取到 [0,1]）；恢复由接线层重新取帧。 */
        data class Paused(val at: Double) : BrushTimelineState()

        /** 入口拒入：输入非法，未产出时间轴；[reason] 分类，[detail] 写明数值与处置方向。 */
        data class Rejected(val reason: RejectionReason, val detail: String) : BrushTimelineState()

        /** 数据不足：输入合法但撑不起一条笔顺轴（零笔画 / 点数不足），上层走待补数据分支。 */
        data class InsufficientData(val reason: InsufficientReason) : BrushTimelineState()
    }

    /** 编排拒入原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
    enum class RejectionReason {
        /** 起 / 止时刻含 NaN 或 ±Infinity，会沿时长与停顿链污染整轴。 */
        NON_FINITE_TIMESTAMP,

        /** 单笔时长 ≤ 0（止笔不晚于起笔），笔画内进度无合法尺度。 */
        STROKE_DURATION_NON_POSITIVE,

        /** 相邻笔画时间倒挂：下一笔起笔早于上一笔止笔（含乱序排笔）。 */
        NEGATIVE_GAP,

        /** 两个不同笔画共用同一时刻（同起笔或同止笔），笔顺无法分列。 */
        DUPLICATE_TIMESTAMP,

        /** 整体时长 ≤ 阈值：末笔止笔与首笔起笔重合，轴退化成一个点。 */
        ZERO_TOTAL_DURATION,

        /** 求解进度含 NaN / ±Infinity；进度只能是有限标量。 */
        NON_FINITE_PROGRESS,
    }

    /** 数据不足原因枚举；与拒入区分：输入合法但信息量不足以成笔成轴。 */
    enum class InsufficientReason {
        /** 笔画列表为空：无笔可编排。 */
        EMPTY_STROKES,

        /** 单笔路径点数 <2：无对偶方向可成段，参照笔锋剖面单点口径。 */
        POINT_COUNT_TOO_LOW,
    }

    /** 编排结果 sealed：成功附只读时间轴；失败复用四态里的拒入 / 数据不足分支。 */
    sealed class BrushTimelineBuildResult {

        /** 编排成功：附不可变时间轴 [timeline]，求解不写回任何内部状态。 */
        data class Ready(val timeline: BuiltTimeline) : BrushTimelineBuildResult()

        /** 入口拒入：委托 [BrushTimelineState.Rejected]，理由与明细同源。 */
        data class Rejected(val state: BrushTimelineState.Rejected) : BrushTimelineBuildResult()

        /** 数据不足：委托 [BrushTimelineState.InsufficientData]，理由同源。 */
        data class InsufficientData(val state: BrushTimelineState.InsufficientData) :
            BrushTimelineBuildResult()
    }

    /**
     * 时间轴阈值集中配置；阈值 / 系数钉在这一处，函数体内不散落魔法数，调参只动本类。
     */
    data class BrushTimelineConfig(
        /** 零时长判定阈值：时长 / 停顿 ≤ 此值按重合处理，避开浮点噪声误判。 */
        val zeroEpsilon: Double = DEFAULT_ZERO_EPSILON,
    ) {
        companion object {
            /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
            val Default: BrushTimelineConfig = BrushTimelineConfig()

            const val DEFAULT_ZERO_EPSILON: Double = 1e-9
        }
    }

    /**
     * 编排入口：把一组笔画几何编排成只读时间轴。校验顺序：空轴闸 → 点数闸 → 非有限闸 →
     * 单笔时长闸 → 重复时间戳闸 → 间隔 / 顺序闸 → 总时长闸；任一不合法落对应 sealed 分支，
     * 不猜默认参数、不读时钟与平台状态。
     *
     * @param inputs 按书写顺序排列的笔画输入；顺序即笔顺，内核不自行重排。
     * @param config 阈值集中配置；默认值见 [BrushTimelineConfig.Default]。
     */
    fun build(
        inputs: List<BrushStrokeInput>,
        config: BrushTimelineConfig = BrushTimelineConfig.Default,
    ): BrushTimelineBuildResult {
        // ① 零笔画：无笔可编排，数据不足态，不产出空轴兜底。
        if (inputs.isEmpty()) {
            return BrushTimelineBuildResult.InsufficientData(
                BrushTimelineState.InsufficientData(InsufficientReason.EMPTY_STROKES),
            )
        }
        // ② 点数不足：<2 无法成段，与笔锋剖面单点口径一致，显式数据不足。
        inputs.forEachIndexed { _, s ->
            if (s.pointCount < MIN_POINT_COUNT) {
                return BrushTimelineBuildResult.InsufficientData(
                    BrushTimelineState.InsufficientData(InsufficientReason.POINT_COUNT_TOO_LOW),
                )
            }
        }
        // ③ 非有限时刻：NaN / ±Infinity 会沿时长、停顿、进度链污染整轴，入口即拒。
        inputs.forEach { s ->
            if (!s.startSeconds.isFinite() || !s.endSeconds.isFinite()) {
                return reject(
                    RejectionReason.NON_FINITE_TIMESTAMP,
                    "时刻非有限（NaN / ±Infinity）：start=${s.startSeconds}, end=${s.endSeconds}；" +
                        "须上层补有效采样时刻",
                )
            }
        }
        // ④ 单笔时长非正：止笔不晚于起笔，笔画内进度无合法尺度（严格大于 0，零时长轴单独在 ⑦ 判）。
        inputs.forEach { s ->
            if (s.endSeconds <= s.startSeconds) {
                return reject(
                    RejectionReason.STROKE_DURATION_NON_POSITIVE,
                    "单笔时长非正：start=${s.startSeconds}, end=${s.endSeconds}；须满足 end > start",
                )
            }
        }
        // ⑤ 重复时间戳：两笔同起笔或同止笔（精确相等），笔顺在该时刻无法分列；首尾相接
        //    （end_i == start_{i+1}）属零停顿，不算重复，予以放行。
        val starts = inputs.map { it.startSeconds }
        val ends = inputs.map { it.endSeconds }
        if (hasDuplicate(starts) || hasDuplicate(ends)) {
            return reject(
                RejectionReason.DUPLICATE_TIMESTAMP,
                "起笔或止笔时刻存在重复：starts=$starts, ends=$ends；不同笔画须占用不同时刻",
            )
        }
        // ⑥ 间隔 / 顺序闸：下一笔起笔不得早于上一笔止笔；乱序排笔一并按倒挂拒绝。
        for (i in 1 until inputs.size) {
            val prev = inputs[i - 1]
            val cur = inputs[i]
            if (cur.startSeconds < prev.endSeconds - config.zeroEpsilon ||
                cur.startSeconds < prev.startSeconds - config.zeroEpsilon
            ) {
                return reject(
                    RejectionReason.NEGATIVE_GAP,
                    "第 ${i - 1} 笔 → 第 $i 笔间隔为负：prev.end=${prev.endSeconds}, " +
                        "cur.start=${cur.startSeconds}；笔顺须时间上不重叠且不降序",
                )
            }
        }
        // ⑦ 总时长为零：末笔止笔与首笔起笔重合，轴退化成点；零长度轴无法定义进度。
        val totalDuration = inputs.last().endSeconds - inputs.first().startSeconds
        if (totalDuration <= config.zeroEpsilon) {
            return reject(
                RejectionReason.ZERO_TOTAL_DURATION,
                "整体时长为零：first.start=${inputs.first().startSeconds}, " +
                    "last.end=${inputs.last().endSeconds}；须为正时长",
            )
        }

        val strokes = inputs.mapIndexed { i, s ->
            val pauseAfter = if (i == inputs.lastIndex) {
                0.0
            } else {
                inputs[i + 1].startSeconds - s.endSeconds
            }
            ScheduledStroke(
                index = i,
                pointCount = s.pointCount,
                profile = s.profile,
                startSeconds = s.startSeconds,
                endSeconds = s.endSeconds,
                pauseAfterSeconds = pauseAfter,
            )
        }
        return BrushTimelineBuildResult.Ready(BuiltTimeline(strokes, totalDuration, config))
    }

    /** 同一类时刻列表内是否存在两两精确相等；浮点容差判定只用于轴端点夹取，重复须为同刻。 */
    private fun hasDuplicate(values: List<Double>): Boolean {
        for (i in values.indices) {
            for (j in i + 1 until values.size) {
                if (values[i] == values[j]) return true
            }
        }
        return false
    }

    /** 拒入结果统一包装：理由枚举 + 可读明细，供 BuildResult 与求解分支同源复用。 */
    private fun reject(
        reason: RejectionReason,
        detail: String,
    ): BrushTimelineBuildResult.Rejected =
        BrushTimelineBuildResult.Rejected(BrushTimelineState.Rejected(reason, detail))

    /** 单笔最少路径点数；<2 无法成段，参照笔锋剖面单点口径。 */
    const val MIN_POINT_COUNT: Int = 2
}

/**
 * 编排成功后的只读时间轴：逐帧求解全部为纯函数，不写回内部状态，可重播、可倒放。
 * 构造只由 [BrushWritingTimeline.build] 产出，外部拿不到可变内部列表。
 */
class BuiltTimeline internal constructor(
    val strokes: List<BrushWritingTimeline.ScheduledStroke>,
    val totalDurationSeconds: Double,
    private val config: BrushWritingTimeline.BrushTimelineConfig,
) {

    /** 笔画总数；供接线层画进度条 / 分笔计数。 */
    val strokeCount: Int get() = strokes.size

    /**
     * 按归一化进度取帧。进度越出 [0,1] 夹取到端点（拖过起点 / 终点是交互常态，夹取即
     * 边界处置）；非有限进度落 [BrushTimelineState.Rejected]。方向为 BACKWARD 时进度镜像
     * 到时间轴另一端，活动笔画内进度同步镜像。
     *
     * @param progress 归一化进度 ∈ [0,1]；越界夹取，NaN / ±Infinity 拒入。
     * @param direction 播放方向；NEUTRAL 按 FORWARD 处理。
     */
    fun frameAt(
        progress: Double,
        direction: BrushWritingTimeline.PlaybackDirection =
            BrushWritingTimeline.PlaybackDirection.FORWARD,
    ): BrushWritingTimeline.BrushTimelineState {
        if (!progress.isFinite()) {
            return BrushWritingTimeline.BrushTimelineState.Rejected(
                BrushWritingTimeline.RejectionReason.NON_FINITE_PROGRESS,
                "求解进度非有限（NaN / ±Infinity）：$progress；须上层补有效进度采样",
            )
        }
        val clamped = progress.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
        val forwardRatio = if (direction == BrushWritingTimeline.PlaybackDirection.BACKWARD) {
            PROGRESS_MAX - clamped
        } else {
            clamped
        }
        return frameAtTime(forwardRatio * totalDurationSeconds, direction)
    }

    /**
     * 按绝对时刻（秒）取帧；时刻越出轴端点夹取到端点。供接线层接真实帧时钟时透传，
     * 内核自身不读时钟。
     */
    fun frameAtTime(
        seconds: Double,
        direction: BrushWritingTimeline.PlaybackDirection =
            BrushWritingTimeline.PlaybackDirection.FORWARD,
    ): BrushWritingTimeline.BrushTimelineState {
        val eps = config.zeroEpsilon
        val time = seconds.coerceIn(strokes.first().startSeconds, strokes.last().endSeconds)
        val finished = time >= strokes.last().endSeconds - eps

        var completedCount = 0
        var activeIndex = -1
        strokes.forEachIndexed { i, s ->
            if (time >= s.endSeconds - eps) {
                completedCount += 1
            } else if (time > s.startSeconds + eps) {
                activeIndex = i
            }
        }
        // 终态：末笔已写完，仍按活动笔保留，使笔画内进度落到 1（不再另计一笔）。
        if (finished && activeIndex < 0) activeIndex = strokes.lastIndex
        val activeStroke = if (activeIndex >= 0) strokes[activeIndex] else null
        val rawInner = if (activeStroke != null) {
            val span = activeStroke.endSeconds - activeStroke.startSeconds
            ((time - activeStroke.startSeconds) / span).coerceIn(PROGRESS_MIN, PROGRESS_MAX)
        } else {
            PROGRESS_MIN
        }
        val activeDone = activeStroke != null && time >= activeStroke.endSeconds - eps
        // 已写完的笔计入 completedCount；活动中（未写完）的笔按序号计入；
        // 笔间停顿 / 未落笔没有活动笔，显形笔数就是已写完笔数。
        val strokesShown = when {
            activeStroke == null -> completedCount
            activeDone -> completedCount
            else -> activeIndex + 1
        }

        val innerProgress = if (activeStroke != null) {
            if (direction == BrushWritingTimeline.PlaybackDirection.BACKWARD) {
                PROGRESS_MAX - rawInner
            } else {
                rawInner
            }
        } else {
            PROGRESS_MIN
        }
        return BrushWritingTimeline.BrushTimelineState.Frame(
            strokesShown = strokesShown,
            innerProgress = innerProgress,
            finished = finished,
        )
    }

    /** 显式暂停：停在归一化进度 [at]，夹取到 [0,1]；暂停不改写时间轴状态。 */
    fun pause(at: Double): BrushWritingTimeline.BrushTimelineState.Paused {
        val clamped = if (at.isFinite()) {
            at.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
        } else {
            PROGRESS_MIN
        }
        return BrushWritingTimeline.BrushTimelineState.Paused(clamped)
    }

    /** 重播：回到起笔时刻的首帧（进度 0，未落笔，未完成）。 */
    fun replay(): BrushWritingTimeline.BrushTimelineState.Frame =
        frameAt(PROGRESS_MIN, BrushWritingTimeline.PlaybackDirection.FORWARD)
            .asFrame()

    /** 倒放回播：从收笔时刻起倒放的首帧（进度 1 对应的时间点，全部已显）。 */
    fun replayReversed(): BrushWritingTimeline.BrushTimelineState.Frame =
        frameAt(PROGRESS_MAX, BrushWritingTimeline.PlaybackDirection.BACKWARD)
            .asFrame()

    /** 帧快照窄化：求解主路径必为 Frame；Rejected 只可能来自非有限进度，调用方见即处置。 */
    private fun BrushWritingTimeline.BrushTimelineState.asFrame():
        BrushWritingTimeline.BrushTimelineState.Frame =
        this as BrushWritingTimeline.BrushTimelineState.Frame

    private companion object {
        /** 进度合法区间下界（0 = 未落笔）。 */
        const val PROGRESS_MIN: Double = 0.0

        /** 进度合法区间上界（1 = 全部写完）。 */
        const val PROGRESS_MAX: Double = 1.0
    }
}
