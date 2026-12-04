package io.legado.app.core.compute

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.isFinite
import kotlin.math.ln

/**
 * 卷轴无极缩放纯 JVM 内核（零 Android / ui 依赖，不持平台 `Paint`、不读字体文件）。
 *
 * 为什么归 core：双指捏合手势增量 → 字号连续缩放系数、锚点不动点换算、松手分档吸附、
 * 上下限钳制与到限回弹幅度、缩放 / 重排节流口径，都是规则化的决策数据；本件只出
 * 「缩放倍率 + 锚点偏移 + 吸附档位 + 钳制 / 回弹 + 节流 / 翻页锁」决策，不量字、不排版、
 * 不绘字形、不接平台触摸事件。
 *
 * 〔与 W81 / W88 的分工〕W81 [GlyphMetricsCache] 供单字宽度 / 字高度量；W88
 * [TypographicRhythm] 在上游度量之后出行距 / 字距 / 段间距四值节奏表。本件在更上游：
 * 手势层先问本件拿到缩放决策，落定倍率再交回 W88 按新字号重算节奏，W81 再量字宽；
 * 本件不度量（宽度 / 字高归 W81）、不排版（断行归 W29、分页归 W55、节奏归 W88）。
 * 真实 sp→px 换算、触摸事件流采样、重排触发与渲染落位另单，本件只预留决策接缝。
 *
 * 〔单位口径〕倍率 scale = 当前字号 / 基准字号（无量纲，1.0 = 基准字号）；锚点偏移 dx/dy
 * 以内容坐标差计（本件不做格↔px 换算）；字号档表单位 px（沿用 W81 `fontSizePx` 口径）。
 * px 落位、手势事件流归接线层。
 *
 * 〔边界口径〕捏合增量为 0 或非有限、锚点落在内容边界之外、字号档 ≤ 0、档位表为空、
 * 基准倍率 / 基准字号 / 上下限非法，均落 [ZoomResult.InsufficientData] 并带非空原因；
 * 禁 `null`、禁静默猜默认倍率兜底、禁空白态。
 */
object ScrollZoomContract {

    // ---- 常量（集中一处，禁散落魔法数；改手感只动这里） ----

    /**
     * 对数增益：捏合比值经 ln 映射到对数尺度，等比值步进产生等对数步进，手感与倍率成比例。
     * 增益 1.0 表示比值倍率直接继承；调大可放大会手反应，调小则收窄。
     */
    const val LN_ZOOM_GAIN: Float = 1.0f

    /** 增量为 0 判定容差：|spanRatio - 1| ≤ 此值视为无增量，属手势采样退化，走显式拒绝分支。 */
    const val ZERO_DELTA_EPSILON: Float = 1e-6f

    /** 回弹系数：到限后超限量按此比例换算回弹幅度；真实施力与弹簧曲线归接线层，本件只出幅度。 */
    const val REBOUND_FACTOR: Float = 0.25f

    /** 回弹幅度上限（相对倍率）：超限量再大，回弹幅度也不超过此值，防止过冲甩飞内容。 */
    const val MAX_REBOUND_AMPLITUDE: Float = 0.2f

    /** 档位同值容差（对数距离）：吸附距离 ≤ 此值视为已在档位上，原因串标注「已是档位」。 */
    const val SNAP_EPSILON: Float = 1e-4f

    // ---- 主入口 ----

    /**
     * 手势进行中的连续缩放（预览态：只出变换倍率与锚点偏移，不吸附、不重排、锁翻页）。
     *
     * 校验顺序：上下文闸 → 手势增量闸 → 锚点闸 → 档位表闸；任一非法落
     * [ZoomResult.InsufficientData]。通过后按对数口径算倍率，再经上下限钳制：未到限返回
     * [ZoomResult.Zoomed]；越限返回 [ZoomResult.Clamped]（带到限标记与回弹幅度）。
     *
     * @param gesture 捏合手势（跨度比 + 捏合中点锚点）。
     * @param context 缩放上下文（基准倍率、上下限、基准字号、档位表、节流相位、当前偏移）。
     */
    fun zoom(gesture: PinchGesture, context: ZoomContext): ZoomResult {
        validateContext(context)?.let { return ZoomResult.InsufficientData(it) }
        validateGesture(gesture)?.let { return ZoomResult.InsufficientData(it) }
        validateAnchor(gesture.anchor)?.let { return ZoomResult.InsufficientData(it) }
        validateTiers(context.tiers)?.let { return ZoomResult.InsufficientData(it) }

        // 对数映射：logScale = ln(base) + gain·ln(ratio)，scale = exp(logScale)；
        // 先按 double 算再回落 Float，避免 ln/exp 中途单精度丢精度。
        val computed = exp(
            ln(context.baseScale.toDouble()) + LN_ZOOM_GAIN * ln(gesture.spanRatio.toDouble()),
        ).toFloat()

        return clampOrZoom(computed, context, gesture.anchor, context.currentOffset)
    }

    /**
     * 松手落定：吸附到最近字号档（按对数距离就近，避免小字号档间距被线性距离压扁）。
     *
     * 仅在落定相位调用；缩放过程中不吸附（见 [zoom]）。档位表为空、含非正档、基准字号
     * ≤ 0、落定倍率非正或非有限，落 [ZoomResult.InsufficientData]；吸附结果再经上下限钳制，
     * 越限走 [ZoomResult.Clamped]，未越限返回 [ZoomResult.Snapped]。
     *
     * @param currentScale 手势落定前的连续倍率（未吸附）。
     * @param context 缩放上下文；档位表与基准字号在此闸内校验。
     */
    fun settle(currentScale: Float, context: ZoomContext): ZoomResult {
        validateContext(context)?.let { return ZoomResult.InsufficientData(it) }
        validateTiers(context.tiers)?.let { return ZoomResult.InsufficientData(it) }
        if (!currentScale.isFinite() || currentScale <= 0f) {
            return ZoomResult.InsufficientData(
                "落定倍率 $currentScale 非正或非有限；须上层回传有效正倍率",
            )
        }

        val nearestTier = nearestTier(currentScale, context)
        val snappedScale = nearestTier / context.baseFontSizePx

        return when (val decision = clampScale(snappedScale, context.minScale, context.maxScale)) {
            is ClampDecision.InRange -> ZoomResult.Snapped(
                scale = snappedScale,
                reason = snapReason(nearestTier, context.baseFontSizePx, snappedScale, currentScale),
            )
            is ClampDecision.ToLimit -> ZoomResult.Clamped(
                scale = decision.limited,
                atLimit = decision.limit,
                reboundAmplitude = reboundAmplitude(decision.excess),
            )
        }
    }

    /** 相位节流决策：进行中预览只做变换不重排；落定后才允许按新倍率重排。 */
    fun shouldRelayout(phase: ZoomPhase): Boolean = phase == ZoomPhase.SETTLED

    /** 翻页锁决策：缩放进行中禁止翻页（防手势与翻页互相打断）；落定后解锁。 */
    fun pageTurnLocked(phase: ZoomPhase): Boolean = phase == ZoomPhase.ACTIVE

    /**
     * 到限回弹幅度：超限量 × 回弹系数，封顶 [MAX_REBOUND_AMPLITUDE]；非正 / 非有限超限量记 0。
     * 幅度为相对倍率的弹簧预伸量，真实施力与动画曲线归接线层。
     */
    fun reboundAmplitude(excess: Float): Float {
        if (!excess.isFinite() || excess <= 0f) return 0f
        val raw = excess * REBOUND_FACTOR
        return if (raw > MAX_REBOUND_AMPLITUDE) MAX_REBOUND_AMPLITUDE else raw
    }

    // ---- 内部实现 ----

    /** 上下文校验：基准倍率 / 基准字号 / 上下限必须为正有限，且 min ≤ max；返回非空原因即非法。 */
    private fun validateContext(context: ZoomContext): String? {
        if (!context.baseScale.isFinite() || context.baseScale <= 0f) {
            return "基准倍率 ${context.baseScale} 非正或非有限；须上层回传有效正基准倍率"
        }
        if (!context.baseFontSizePx.isFinite() || context.baseFontSizePx <= 0f) {
            return "基准字号 ${context.baseFontSizePx}px 非正；须上层回传有效正基准字号"
        }
        if (!context.minScale.isFinite() || !context.maxScale.isFinite()) {
            return "缩放上下限（${context.minScale} / ${context.maxScale}）含非有限值；须回传有限倍率边界"
        }
        if (context.minScale <= 0f || context.maxScale <= 0f) {
            return "缩放上下限（${context.minScale} / ${context.maxScale}）含非正值；倍率边界必须为正"
        }
        if (context.minScale > context.maxScale) {
            return "下限 ${context.minScale} 大于上限 ${context.maxScale}；边界配置倒置，须先核对倍率区间"
        }
        return null
    }

    /** 手势增量校验：跨度比必须为正有限，且与 1 的偏差超 [ZERO_DELTA_EPSILON]（无增量属采样退化）。 */
    private fun validateGesture(gesture: PinchGesture): String? {
        val ratio = gesture.spanRatio
        if (!ratio.isFinite()) {
            return "捏合增量非有限（$ratio）：跨度比含 NaN / 无穷；须上层回传有限手势采样"
        }
        if (ratio <= 0f) {
            return "捏合跨度比 $ratio 非正；两指跨度必须为正，比值不可 ≤ 0"
        }
        if (abs(ratio - 1f) <= ZERO_DELTA_EPSILON) {
            return "捏合增量为 0：跨度比 $ratio 与 1 的偏差 ≤ $ZERO_DELTA_EPSILON；" +
                "手势未产生形变，不产生缩放决策"
        }
        return null
    }

    /** 锚点校验：捏合中点必须落在内容边界闭区间内；在内容外无法作不动点换算。 */
    private fun validateAnchor(anchor: ZoomAnchor): String? {
        val b = anchor.content
        if (!b.width.isFinite() || !b.height.isFinite() || b.width <= 0f || b.height <= 0f) {
            return "内容边界（${b.width} × ${b.height}）非法；须上层回传有效正内容尺寸"
        }
        if (!anchor.x.isFinite() || !anchor.y.isFinite()) {
            return "锚点坐标（${anchor.x}, ${anchor.y}）非有限；须回传有限捏合中点"
        }
        if (anchor.x < 0f || anchor.x > b.width || anchor.y < 0f || anchor.y > b.height) {
            return "锚点（${anchor.x}, ${anchor.y}）落在内容边界（${b.width} × ${b.height}）之外；" +
                "不动点换算无定义，须上层核对锚点投影"
        }
        return null
    }

    /** 档位表校验：空表不猜默认档；任一档 ≤ 0 或非有限属字号几何非法。 */
    private fun validateTiers(tiers: List<Float>): String? {
        if (tiers.isEmpty()) {
            return "字号档表为空：无就近吸附档位可取，亦不猜默认档；须上层回传档位表"
        }
        val bad = tiers.firstOrNull { !it.isFinite() || it <= 0f }
        if (bad != null) {
            return "字号档 $bad px ≤ 0 或非有限；档位必须为正，须核对档位表来源"
        }
        return null
    }

    /** 钳制分派：computed 在区间内回 Zoomed（带锚点偏移）；越限回 Clamped（带到限标记与回弹幅度）。 */
    private fun clampOrZoom(
        computed: Float,
        context: ZoomContext,
        anchor: ZoomAnchor,
        currentOffset: AnchorOffset?,
    ): ZoomResult {
        return when (val decision = clampScale(computed, context.minScale, context.maxScale)) {
            is ClampDecision.InRange -> ZoomResult.Zoomed(
                scale = computed,
                anchorOffset = anchorOffset(anchor, context.baseScale, computed, currentOffset),
            )
            is ClampDecision.ToLimit -> ZoomResult.Clamped(
                scale = decision.limited,
                atLimit = decision.limit,
                reboundAmplitude = reboundAmplitude(decision.excess),
            )
        }
    }

    /**
     * 锚点不动点换算：保持锚点内容点在新倍率下仍落在同一视口点。
     *
     * 视口坐标 v = c·s − o；锚点不动 ⇒ v_old = v_new ⇒ o_new = o_old + p·(s_new − s_old)。
     * 旧偏移缺省记 0（手势起始未持偏移时）。
     */
    private fun anchorOffset(
        anchor: ZoomAnchor,
        oldScale: Float,
        newScale: Float,
        currentOffset: AnchorOffset?,
    ): AnchorOffset {
        val base = currentOffset ?: AnchorOffset(0f, 0f)
        val delta = newScale - oldScale
        return AnchorOffset(
            dx = base.dx + anchor.x * delta,
            dy = base.dy + anchor.y * delta,
        )
    }

    /** 上下限钳制：区间内回 InRange；越限回 ToLimit（有限倍率、到限标记、超限量）。 */
    private fun clampScale(scale: Float, minScale: Float, maxScale: Float): ClampDecision = when {
        scale > maxScale -> ClampDecision.ToLimit(
            limited = maxScale,
            limit = ZoomLimit.TOP,
            excess = scale - maxScale,
        )
        scale < minScale -> ClampDecision.ToLimit(
            limited = minScale,
            limit = ZoomLimit.BOTTOM,
            excess = minScale - scale,
        )
        else -> ClampDecision.InRange(scale)
    }

    /** 就近档位：按对数距离 |ln(tier / baseFont) − ln(currentScale)| 取最小；并列按档位升序取小档保证确定性。 */
    private fun nearestTier(currentScale: Float, context: ZoomContext): Float {
        val targetLog = ln(currentScale.toDouble())
        return context.tiers.minWithOrNull(
            compareBy(
                { tier -> abs(ln(tier / context.baseFontSizePx) - targetLog) },
                { it },
            ),
        ) ?: context.tiers.first()
    }

    /** 吸附原因串：与当前倍率已在档上（对数距离 ≤ 容差）时标注「已是档位」，否则标注就近吸附。 */
    private fun snapReason(
        nearestTier: Float,
        baseFontSizePx: Float,
        snappedScale: Float,
        currentScale: Float,
    ): String {
        val alreadyOnTier = abs(ln(snappedScale.toDouble()) - ln(currentScale.toDouble())) <= SNAP_EPSILON
        val prefix = if (alreadyOnTier) "已是档位" else "松手吸附最近字号档"
        return "$prefix：${nearestTier}px（基准 ${baseFontSizePx}px，倍率 $snappedScale）"
    }

    /** 钳制内部判定载体：区间内 / 到限（含有限倍率、标记、超限量）；private 不外露给接线层。 */
    private sealed class ClampDecision {
        data class InRange(val scale: Float) : ClampDecision()

        data class ToLimit(
            val limited: Float,
            val limit: ZoomLimit,
            val excess: Float,
        ) : ClampDecision()
    }
}

/**
 * 捏合手势采样（纯数据；事件流采样归接线层，本件只消费跨度比与中点）。
 *
 * @param spanRatio 跨度比 = 当前两指跨度 / 上一事件跨度；>1 放大，<1 缩小，=1 无增量。
 * @param anchor 捏合中点（内容坐标系），缩放不动点。
 */
data class PinchGesture(
    val spanRatio: Float,
    val anchor: ZoomAnchor,
)

/**
 * 缩放锚点：捏合中点在内容坐标系的位置，连同内容边界供「锚点在内容外」显式判定。
 *
 * @param x 锚点横向内容坐标。@param y 锚点纵向内容坐标。@param content 当前内容边界。
 */
data class ZoomAnchor(
    val x: Float,
    val y: Float,
    val content: ContentBounds,
)

/** 内容边界（内容坐标系宽高）；非正尺寸属上下文非法，走拒绝分支。 */
data class ContentBounds(
    val width: Float,
    val height: Float,
)

/** 锚点偏移：重排后保持锚点不动所需的视口滚动位移差（内容坐标系）。 */
data class AnchorOffset(
    val dx: Float,
    val dy: Float,
)

/**
 * 缩放上下文（不可变纯数据）。
 *
 * @param baseScale 手势起始基准倍率（1.0 = 基准字号）。
 * @param minScale 倍率下限（正，≤ 上限）。@param maxScale 倍率上限（正）。
 * @param baseFontSizePx 基准字号（px，沿用 W81 口径）。
 * @param tiers 字号档表（px，全部为正；空表 / 非正档走显式拒绝分支）。
 * @param phase 节流相位：进行中预览不重排，落定后重排。
 * @param currentOffset 起始视口偏移；缺省记 0。
 */
data class ZoomContext(
    val baseScale: Float,
    val minScale: Float,
    val maxScale: Float,
    val baseFontSizePx: Float,
    val tiers: List<Float>,
    val phase: ZoomPhase,
    val currentOffset: AnchorOffset?,
)

/** 节流相位：ACTIVE = 手势进行中（预览只变换、锁翻页、不重排）；SETTLED = 松手落定（可重排、解锁）。 */
enum class ZoomPhase {
    ACTIVE,
    SETTLED,
}

/** 到限标记：TOP = 触上限；BOTTOM = 触下限。 */
enum class ZoomLimit {
    TOP,
    BOTTOM,
}

/**
 * 缩放封闭结果：进行中预览 / 落定吸附 / 到限钳制 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式、字距微调、触摸事件采样、真实 sp→px 换算与渲染落位不在本件，归接线层与后续端口单。
 */
sealed class ZoomResult {

    /**
     * 进行中预览：连续缩放倍率 + 锚点偏移；本态不吸附档位、不触发重排、翻页锁定。
     *
     * @param scale 当前连续倍率（未吸附，未经档位表取整）。
     * @param anchorOffset 保持锚点不动所需的视口偏移差；落定重排后由接线层施加。
     */
    data class Zoomed(
        val scale: Float,
        val anchorOffset: AnchorOffset,
    ) : ZoomResult()

    /**
     * 落定吸附：松手后就近吸附到字号档；仅落定相位产出，缩放过程中不吸附。
     *
     * @param scale 吸附后倍率（档内字号 / 基准字号）。
     * @param reason 吸附档位与依据（中文短句，可直接展示核对）。
     */
    data class Snapped(
        val scale: Float,
        val reason: String,
    ) : ZoomResult()

    /**
     * 到限钳制：倍率被夹回上下限内，附带到限标记与回弹幅度。
     *
     * @param scale 钳制后倍率（= 到限边界值）。@param atLimit 到限标记（上限 / 下限）。
     * @param reboundAmplitude 到限回弹幅度（相对倍率弹簧预伸量，≤ [ScrollZoomContract.MAX_REBOUND_AMPLITUDE]）。
     */
    data class Clamped(
        val scale: Float,
        val atLimit: ZoomLimit,
        val reboundAmplitude: Float,
    ) : ZoomResult()

    /**
     * 数据不足 / 规格非法：增量为 0 或非有限、锚点在内容外、档位表为空、字号档 ≤ 0、
     * 基准倍率 / 字号 / 上下限非法；上层须先补数据或核对来源再决策，不得猜默认倍率兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : ZoomResult()
}
