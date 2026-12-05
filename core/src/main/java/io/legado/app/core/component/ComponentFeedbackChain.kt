package io.legado.app.core.component

/**
 * 组件手势 → 反馈编排链（core 纯 JVM 内核 · 功能侧编排项，视觉接缝）。
 *
 * 〔为什么需要本文件〕既有 [ComponentStateMachine] 解决「态 × 业务事件 → 下一态」的合法迁移表，
 * [ComponentInteractionContract] 解决「布尔快照 → 唯一交互态」的归并优先级；本文件补上第三层：
 * 一串原始手势事件（按下 / 移动 / 抬起 / 取消 / 长按触发）按位移与时长阈值，归并成
 * 「静息 → 按压 → 拖拽 / 长按 → 释放 → 回弹」的反馈帧序列，并为每一帧给出动效档位
 * （时长、缓动名、缩放 / 透明度 / 位移幅度）。
 *
 * 〔分工边界〕本件**只编排状态与档位**：输出的是纯数据帧与判定结论，不持有任何动画实现。
 * 动画如何播放（spring 曲线、Compose 动画、线程帧驱动）归视觉层；组件七态状态迁移归既有
 * [ComponentStateMachine]，本链不复制、不改写它的迁移表。
 *
 * 〔纯度承诺〕纯函数簇：无 IO、无 clock、无随机、无可变全局；同一 (events, thresholds, tiers)
 * 多次编排必得同一结果（[chain] 确定性）。不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`；缓动只给名字字符串，不含曲线实现。
 *
 * 〔边界口径〕空序列、时间戳倒序、位移负值、阈值集缺失 / 非法、档位表空 / 缺档，一律返回
 * [FeedbackChainResult.InsufficientData] 并带可读原因；取消返回 [FeedbackChainResult.Cancelled]；
 * 多手势互斥登记被抑制项返回 [FeedbackChainResult.Conflict]；正常收口返回 [FeedbackChainResult.Chained]。
 */
object ComponentFeedbackChain {

    /**
     * 编排入口：事件序列 + 阈值集 + 档位表 → 反馈结果。
     *
     * 校验顺序（任一前置分支命中即收口，不再向下编排）：
     * 1. 事件序列空 → [FeedbackChainResult.InsufficientData]；
     * 2. 阈值集缺失（null）或阈值非正 → [FeedbackChainResult.InsufficientData]；
     * 3. 档位表为空或缺相位档 → [FeedbackChainResult.InsufficientData]；
     * 4. 时间戳非单调递增（倒序 / 回退）→ [FeedbackChainResult.InsufficientData]；
     * 5. 位移为负 → [FeedbackChainResult.InsufficientData]。
     *
     * @param events 手势事件序列；纯数据，不被本函数改写
     * @param thresholds 位移 / 时长阈值集；null 表示缺失，走显式拒绝分支
     * @param tiers 相位 → 动效档位表；空表或缺相位档走显式拒绝分支
     */
    fun chain(
        events: List<FeedbackEvent>,
        thresholds: FeedbackThresholds?,
        tiers: Map<ChainPhase, MotionTier>,
    ): FeedbackChainResult {
        if (events.isEmpty()) {
            return FeedbackChainResult.InsufficientData("事件序列为空：至少需要一次按下事件")
        }
        if (thresholds == null) {
            return FeedbackChainResult.InsufficientData("阈值集缺失：未提供位移与时长阈值")
        }
        if (!thresholds.isValid()) {
            return FeedbackChainResult.InsufficientData(
                "阈值集非法：长按时长与拖拽位移阈值必须为正数"
            )
        }
        if (tiers.isEmpty()) {
            return FeedbackChainResult.InsufficientData("档位表空：未登记任何相位动效档位")
        }
        val missingPhase = REQUIRED_PHASES.firstOrNull { !tiers.containsKey(it) }
        if (missingPhase != null) {
            return FeedbackChainResult.InsufficientData(
                "档位表缺少相位档：${missingPhase.label}"
            )
        }
        val reversed = detectReversedTimestamps(events)
        if (reversed != null) {
            return FeedbackChainResult.InsufficientData(
                "时间戳倒序：事件 #${reversed.first} 的 ${reversed.second}ms 早于前一事件"
            )
        }
        val negative = events.firstOrNull { it.displacementPx < 0.0 }
        if (negative != null) {
            return FeedbackChainResult.InsufficientData(
                "位移负值：事件 ${kindLabel(negative.kind)}@${negative.timestampMillis}ms " +
                    "位移 ${negative.displacementPx}px 不允许为负"
            )
        }

        val frames = mutableListOf<FeedbackFrame>()
        var pressTime: Long? = null
        var maxDisplacement = 0.0
        var longPressFired = false

        for ((index, event) in events.withIndex()) {
            when (event.kind) {
                GestureKind.PressDown -> {
                    pressTime = event.timestampMillis
                    frames.add(FeedbackFrame(ChainPhase.PRESSED, tiers.getValue(ChainPhase.PRESSED), event.timestampMillis))
                }
                GestureKind.Move -> {
                    maxDisplacement = maxOf(maxDisplacement, event.displacementPx)
                    if (event.displacementPx >= thresholds.dragDisplacementPx) {
                        frames.add(FeedbackFrame(ChainPhase.DRAGGING, tiers.getValue(ChainPhase.DRAGGING), event.timestampMillis))
                    } else {
                        // 未越拖拽阈值的移动仍处按压相位，沿用按压档。
                        frames.add(FeedbackFrame(ChainPhase.PRESSED, tiers.getValue(ChainPhase.PRESSED), event.timestampMillis))
                    }
                }
                GestureKind.LongPressTrigger -> {
                    longPressFired = true
                    frames.add(FeedbackFrame(ChainPhase.LONG_PRESSED, tiers.getValue(ChainPhase.LONG_PRESSED), event.timestampMillis))
                }
                GestureKind.Cancel -> {
                    return FeedbackChainResult.Cancelled(
                        frames = frames.toList(),
                        reason = "手势被取消（事件 #$index @${event.timestampMillis}ms）：反馈回静息，不发回弹帧",
                    )
                }
                GestureKind.Release -> {
                    val duration = pressTime?.let { event.timestampMillis - it } ?: 0L
                    val verdict = resolveVerdict(
                        maxDisplacement = maxDisplacement,
                        durationMillis = duration,
                        longPressFired = longPressFired,
                        thresholds = thresholds,
                    )
                    frames.add(FeedbackFrame(ChainPhase.RELEASED, tiers.getValue(ChainPhase.RELEASED), event.timestampMillis))
                    frames.add(FeedbackFrame(ChainPhase.SPRING_BACK, tiers.getValue(ChainPhase.SPRING_BACK), event.timestampMillis))
                    return finishWithVerdict(frames.toList(), verdict)
                }
            }
        }

        // 序列走完没有 RELEASE / CANCEL：按压悬置，数据不足以收口成一次完整反馈。
        return FeedbackChainResult.InsufficientData(
            "事件序列未收口：末尾既无抬起（RELEASE）也无取消（CANCEL），悬置在按压链路上"
        )
    }

    /**
     * 按优先级在候选手势中定唯一结论：拖拽 > 长按 > 点击。
     *
     * 〔为什么是这条序〕位移越阈说明手势已进入拖动轨道，拖动意图压过长按；长按触发过的
     * 手势，其停留意图压过一次快速点击。被压下的候选由 [finishWithVerdict] 登记进抑制表。
     */
    private fun resolveVerdict(
        maxDisplacement: Double,
        durationMillis: Long,
        longPressFired: Boolean,
        thresholds: FeedbackThresholds,
    ): GestureVerdict = when {
        maxDisplacement >= thresholds.dragDisplacementPx -> GestureVerdict.DRAG
        longPressFired || durationMillis >= thresholds.longPressDurationMillis -> GestureVerdict.LONG_PRESS
        else -> GestureVerdict.TAP
    }

    /**
     * 收口：胜者按下整条优先级链上的低优先备选，登记为抑制项；无低优先备选（点击收口）
     * → [FeedbackChainResult.Chained]；存在被压下项 → [FeedbackChainResult.Conflict]。
     */
    private fun finishWithVerdict(
        frames: List<FeedbackFrame>,
        winner: GestureVerdict,
    ): FeedbackChainResult {
        val suppressed = GestureVerdict.entries
            .filter { it.priorityRank > winner.priorityRank }
            .sortedBy { it.priorityRank }
            .map {
                SuppressedGesture(
                    verdict = it,
                    reason = "被 ${winner.label} 互斥压制：${it.label} 优先级低于 ${winner.label}",
                )
            }
        return if (suppressed.isEmpty()) {
            FeedbackChainResult.Chained(frames)
        } else {
            FeedbackChainResult.Conflict(
                frames = frames,
                suppressed = suppressed,
                reason = "同刻多手势竞争：收口为 ${winner.label}，其余低优先候选已登记抑制",
            )
        }
    }

    /** 回退检测：返回首个倒序位置（下标, 时间戳）；单调递增返回 null。 */
    private fun detectReversedTimestamps(events: List<FeedbackEvent>): Pair<Int, Long>? {
        var previous: Long? = null
        events.forEachIndexed { index, event ->
            val prev = previous
            if (prev != null && event.timestampMillis < prev) {
                return Pair(index, event.timestampMillis)
            }
            previous = event.timestampMillis
        }
        return null
    }

    /** 编排必须覆盖的相位档；[REST] 为基线档，缺省不阻塞链路。 */
    private val REQUIRED_PHASES: List<ChainPhase> = listOf(
        ChainPhase.PRESSED,
        ChainPhase.DRAGGING,
        ChainPhase.LONG_PRESSED,
        ChainPhase.RELEASED,
        ChainPhase.SPRING_BACK,
    )

    /** 事件类型可读名（data object 无 .name，统一在此回写，供拒绝原因落字）。 */
    private fun kindLabel(kind: GestureKind): String = when (kind) {
        GestureKind.PressDown -> "PressDown"
        GestureKind.Move -> "Move"
        GestureKind.Release -> "Release"
        GestureKind.Cancel -> "Cancel"
        GestureKind.LongPressTrigger -> "LongPressTrigger"
    }
}

/**
 * 手势事件封闭集合：编排链只认这五类原始手势，视觉层把平台指针事件翻译成这里的对象。
 *
 * 〔为什么用 sealed interface〕与 [ComponentEvent] 同一写法：封闭集合便于 when 穷尽，
 * 新增手势必须改本文件，不会出现漏分支的静默兜底。
 */
sealed interface GestureKind {

    /** 按下（touchstart / mousedown）：链路起点。 */
    data object PressDown : GestureKind

    /** 移动：携带相对按下点的累计位移。 */
    data object Move : GestureKind

    /** 抬起：链路收口，进入释放 → 回弹。 */
    data object Release : GestureKind

    /** 取消：手势被系统 / 手势冲突打断，回静息，不发回弹帧。 */
    data object Cancel : GestureKind

    /** 长按触发：停留越过时长阈值时由手势层补发一次。 */
    data object LongPressTrigger : GestureKind
}

/**
 * 原始手势事件：纯数据，不可变。
 *
 * @param kind 事件类型
 * @param timestampMillis 事件时间戳（单调递增，单位毫秒；由调用方时钟读入后传入，本链不读 clock）
 * @param displacementPx 相对按下点的累计位移绝对值（单位像素；不允许为负，负值走拒绝分支）
 */
data class FeedbackEvent(
    val kind: GestureKind,
    val timestampMillis: Long,
    val displacementPx: Double = 0.0,
)

/**
 * 阈值集：判定点击 / 长按 / 拖拽的两条界值。
 *
 * @param longPressDurationMillis 长按时长阈值（毫秒）：停留 ≥ 此值记长按候选
 * @param dragDisplacementPx 拖拽位移阈值（像素）：累计位移 ≥ 此值记拖拽候选
 */
data class FeedbackThresholds(
    val longPressDurationMillis: Long,
    val dragDisplacementPx: Double,
) {
    /** 阈值自校验：两条界值都必须为正；非正走 InsufficientData 拒绝分支。 */
    fun isValid(): Boolean = longPressDurationMillis > 0L && dragDisplacementPx > 0.0

    companion object {
        /** 内置默认阈值档（纯数值档位，不绑平台）；调用方也可自建阈值集注入。 */
        val Default: FeedbackThresholds = FeedbackThresholds(
            longPressDurationMillis = 400L,
            dragDisplacementPx = 12.0,
        )
    }
}

/**
 * 链相位：反馈帧沿「静息 → 按压 → 拖拽 / 长按 → 释放 → 回弹」推进。
 *
 * 〔静息位〕[REST] 是链路起点基线档；正常链路上由按压帧接续，静息档供装配层回读基线动效。
 */
enum class ChainPhase(val label: String) {
    /** 静息：链路起点 / 取消回落后的基线。 */
    REST("静息"),

    /** 按压：按下瞬时，未越位移阈值。 */
    PRESSED("按压"),

    /** 拖拽：位移越阈，进入拖动轨道。 */
    DRAGGING("拖拽"),

    /** 长按：停留越时长阈值（或收到长按触发事件）。 */
    LONG_PRESSED("长按"),

    /** 释放：抬起瞬时。 */
    RELEASED("释放"),

    /** 回弹：释放后回静息的复位帧。 */
    SPRING_BACK("回弹"),
}

/**
 * 动效档位：只给数值与缓动名，不含任何动画实现。
 *
 * @param durationMillis 该相位动效时长（毫秒）；0 表示跟手 / 无过渡
 * @param easingName 缓动类型名（自给命名，视觉层按名映射曲线；本件不引动画库）
 * @param scaleAmplitude 缩放幅度（相对 1.0 的偏移档位，0 为不缩放）
 * @param opacityAmplitude 透明度幅度（0..1 区间内的偏移档位，0 为不动透明度）
 * @param displacementAmplitude 位移幅度（无量纲档位；视觉层自行换算像素）
 */
data class MotionTier(
    val durationMillis: Long,
    val easingName: String,
    val scaleAmplitude: Double,
    val opacityAmplitude: Double,
    val displacementAmplitude: Double,
)

/**
 * 反馈帧：链路上某一相位在某时刻的一档动效数据。
 *
 * @param phase 链相位
 * @param tier 该相位动效档位
 * @param atMillis 落帧时间戳（取自触发事件，本链不另排时间）
 */
data class FeedbackFrame(
    val phase: ChainPhase,
    val tier: MotionTier,
    val atMillis: Long,
)

/**
 * 手势判定结论：一次收口只出一项；互斥时其余候选登记为抑制项。
 *
 * @param priorityRank 优先级序号：号小优先（DRAG 最高，TAP 最低）。
 */
enum class GestureVerdict(val label: String, val priorityRank: Int) {
    /** 点击：短停留、小位移抬起。 */
    TAP("点击", priorityRank = 3),

    /** 长按：停留越时长阈值，位移未越阈。 */
    LONG_PRESS("长按", priorityRank = 2),

    /** 拖拽：位移越阈值，拖动意图最高。 */
    DRAG("拖拽", priorityRank = 1),
}

/**
 * 被抑制手势登记：互斥压下的候选及其原因。
 *
 * @param verdict 被压下的手势判定
 * @param reason 压制原因（谁压过谁、优先级序号依据）
 */
data class SuppressedGesture(
    val verdict: GestureVerdict,
    val reason: String,
)

/**
 * 编排结果封闭集合：四态穷尽，边界全部落类型，禁 null 兜底。
 *
 * - [Chained]：单手势收口，帧序列完整；
 * - [Conflict]：多手势竞争，已按优先级互斥并登记抑制项；
 * - [Cancelled]：手势取消，已有帧保留，回静息不发回弹；
 * - [InsufficientData]：输入不足以编排（空序列 / 倒序 / 负位移 / 阈值缺失 / 档位表空 / 未收口）。
 */
sealed interface FeedbackChainResult {

    /** 正常收口：无竞争，输出完整反馈帧序列。 */
    data class Chained(val frames: List<FeedbackFrame>) : FeedbackChainResult

    /** 竞争收口：高优先结论胜出，[suppressed] 登记被互斥压下的候选。 */
    data class Conflict(
        val frames: List<FeedbackFrame>,
        val suppressed: List<SuppressedGesture>,
        val reason: String,
    ) : FeedbackChainResult

    /** 取消收口：[frames] 为取消前已落的帧；不发回弹帧。 */
    data class Cancelled(val frames: List<FeedbackFrame>, val reason: String) : FeedbackChainResult

    /** 数据不足：[reason] 写明命中的拒绝分支；不落任何帧。 */
    data class InsufficientData(val reason: String) : FeedbackChainResult
}

/** 档位表内置默认件：视觉层未自定义时可直接取用；表内数值是档位，不是实现。 */
object DefaultFeedbackTiers {

    /** 全相位默认档位表（六相位齐套；缺相位档会被编排入口显式拒绝）。 */
    val all: Map<ChainPhase, MotionTier> = mapOf(
        ChainPhase.REST to MotionTier(0L, "linear-hold", 0.0, 0.0, 0.0),
        ChainPhase.PRESSED to MotionTier(120L, "spring-snap", 0.04, 0.08, 0.0),
        ChainPhase.DRAGGING to MotionTier(0L, "linear-track", 0.0, 0.0, 1.0),
        ChainPhase.LONG_PRESSED to MotionTier(180L, "ease-out-soft", 0.06, 0.12, 0.0),
        ChainPhase.RELEASED to MotionTier(160L, "spring-overshoot", 0.02, 0.04, 0.0),
        ChainPhase.SPRING_BACK to MotionTier(260L, "spring-rebound", 0.0, 0.0, 0.1),
    )
}
