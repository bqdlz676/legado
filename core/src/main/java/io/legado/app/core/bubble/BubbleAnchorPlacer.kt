package io.legado.app.core.bubble

import kotlin.math.max
import kotlin.math.min
import io.legado.app.core.bubble.BubbleAnchorOutcome.BottomSheetDrawer
import io.legado.app.core.bubble.BubbleAnchorOutcome.PlacedAbove
import io.legado.app.core.bubble.BubbleAnchorOutcome.PlacedBelow
import io.legado.app.core.bubble.BubbleAnchorOutcome.PlacedLeft
import io.legado.app.core.bubble.BubbleAnchorOutcome.PlacedRight

/**
 * 气泡锚点排布与避让裁决纯 JVM 内核（A 段纯新增；core 侧只做几何排布裁决，
 * 不画气泡、不改字号、不读平台窗口、不读时钟、不取随机值）。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-02-气泡协议.md:21` 交互铁律：
 *  - 「气泡显示在原文上方 8dp，箭头对准原字水平中心」→ 默认翻向上方，锚点气口
 *    [ANCHOR_GAP_DP]，上 / 下摆放时气泡水平中心对齐命中矩形水平中心；
 *  - 「上方超界自动翻到下方」→ 上方放不下依次翻下方；横排两侧再翻左 / 右；
 *  - 「不遮当前句：气泡永远盖在已读行之上，遮住的是上方行」→ 翻向优先级先读侧后未读侧；
 *  - 「半屏 sheet：详情占屏 ≤ 60%，原文自动滚到不被遮的位置；关闭后滚动位置与文字一字不差」
 *    → 底部抽屉高度封顶 [DRAWER_HEIGHT_RATIO]，带最小滚动补偿量；关闭按同一输入重算复原；
 *  - 切片 :26 「底部半屏 sheet，原文永远在场」→ 抽屉为半屏底部形态，不跳全屏。
 *
 * 〔单位口径〕本件所有几何量为同一平面内的纯数值（dp 口径，浮点），坐标原点为可视区
 * 左上角，x 向右、y 向下；dp↔px 换算、状态栏 / 导航栏真实高度取值归上层端口注入，
 * 本件不碰 Android 类型。决策数据全部不可变；同输入两次裁决逐位相等，禁缓存上一次浮点结果。
 *
 * 〔翻向裁决次序〕INLINE_BUBBLE：上方 → 下方 → 横排左 / 右（竖排右 / 左）→ 底部半屏抽屉；
 * DETAIL_SHEET：直接进底部半屏抽屉。四边皆放不下且抽屉也容不下，落 [Unplaceable]，
 * 带非空原因，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔复原契约〕打开前由上层留存 [BubblePlacementRequest] 与命中矩形；关闭时用同一请求调
 * [replay] 重算，再用 [sameAnchor] 逐字段比对命中矩形；滚动回退取补偿量的 [inverse]。
 * 结论全部由输入重算得到，不依赖上次排布留下的任何浮点快照。
 */
object BubbleAnchorPlacer {

    /** 气泡与原文命中矩形的气口（dp）。锚点：切片-02 :21「原文上方 8dp」。 */
    const val ANCHOR_GAP_DP: Float = 8f

    /** 半屏抽屉高度占可视可用高度的上限。锚点：切片-02 :21「详情占屏 ≤ 60%」。 */
    const val DRAWER_HEIGHT_RATIO: Float = 0.60f

    /**
     * 气泡最小可用宽（dp，兜底）。规格未给气泡最小宽度：窄于此值一行有效字都排不下，
     * 该侧视为放不下；取值 120dp 约一行短词释义的经验下界，接线层可按字号档位复核。
     */
    const val MIN_PANEL_WIDTH_DP: Float = 120f

    /**
     * 气泡最小可用高（dp，兜底）。规格未给气泡最小高度：低于此值面板容不下标题 + 两行释义，
     * 不进排布裁决；取值 40dp 约两行正文加内边距的经验下界。
     */
    const val MIN_PANEL_HEIGHT_DP: Float = 40f

    /** 浮点贴边容差（dp）：恰好压边不算溢出，避免临界值被误判超界。 */
    private const val FIT_EPSILON: Float = 1e-6f

    /**
     * 排布裁决入口。纯函数：不改入参、不持有可变状态、不抛受检异常；非法维度落
     * [BubbleAnchorOutcome.Unplaceable] 并带回原因。
     *
     * @param request 排布请求：命中矩形、气泡期望尺寸、可视区、安全区、排版流向、模式、滚动偏移快照。
     * @return 六态结论：[PlacedAbove] / [PlacedBelow] / [PlacedLeft] / [PlacedRight] /
     *   [BottomSheetDrawer] / [Unplaceable]。
     */
    fun place(request: BubblePlacementRequest): BubbleAnchorOutcome {
        validate(request)?.let { return it }

        val safe = usableRegion(request.viewport, request.insets)
            ?: return unplaceable(request, "安全区大于可视区，可用区域不存在")

        if (request.mode == PlacementMode.DETAIL_SHEET) {
            return buildDrawer(request, safe)
        }

        val inline = tryInline(request, safe)
        if (inline != null) return inline

        return buildDrawer(request, safe)
    }

    /**
     * 复原重算入口：与 [place] 同一纯函数；关闭时按留存请求原样回传，结果必须与打开前
     * 逐字段一致。本函数不读任何缓存，仅做转发，保证复算路径与首算路径同一套裁决。
     */
    fun replay(request: BubblePlacementRequest): BubbleAnchorOutcome = place(request)

    /**
     * 关闭时滚动补偿的逆向量：首算补偿向前挪多少，关闭就往回挪多少；上层回滚后再按
     * [replay] 复算锚点。符号约定与 [ScrollCompensation] 一致：正值为内容需要向该方向让位的量。
     */
    fun inverseCompensation(outcome: BubbleAnchorOutcome): ScrollCompensation =
        outcome.compensation.inverse()

    /**
     * 命中矩形复原比对：四个字段逐一相等才算锚点一字不差；浮点由同一输入重算得到，
     * 不引入容差掩盖漂移。两矩形任一维度不等即返回 false。
     */
    fun sameAnchor(a: BubbleAnchorRect, b: BubbleAnchorRect): Boolean =
        a.x == b.x && a.y == b.y && a.width == b.width && a.height == b.height

    // ---- 内部实现 ----

    /** 输入合法性闸：逐条给原因，非法不落任何矩形结论。 */
    private fun validate(request: BubblePlacementRequest): BubbleAnchorOutcome.Unplaceable? {
        val anchor = request.anchor
        if (!anchor.isFinite() || anchor.width <= 0f || anchor.height <= 0f) {
            return unplaceable(request, "命中矩形非法：非有限值或宽高非正")
        }
        val panel = request.panel
        if (!panel.isFinite() || panel.width <= 0f || panel.height <= 0f) {
            return unplaceable(request, "气泡期望尺寸非法：非有限值或宽高非正")
        }
        if (panel.width < MIN_PANEL_WIDTH_DP || panel.height < MIN_PANEL_HEIGHT_DP) {
            return unplaceable(
                request,
                "气泡尺寸小于最小可用宽高（${MIN_PANEL_WIDTH_DP}dp × ${MIN_PANEL_HEIGHT_DP}dp）",
            )
        }
        val viewport = request.viewport
        if (!viewport.isFinite() || viewport.width <= 0f || viewport.height <= 0f) {
            return unplaceable(request, "可视区非法：非有限值或宽高非正")
        }
        val insets = request.insets
        if (!insets.isFinite() || insets.top < 0f || insets.bottom < 0f ||
            insets.left < 0f || insets.right < 0f
        ) {
            return unplaceable(request, "安全区偏移非法：出现负值或非有限值")
        }
        return null
    }

    /** 扣掉安全区后的可用矩形；安全区占满或超出可视区时返回 null。 */
    private fun usableRegion(
        viewport: BubbleViewport,
        insets: BubbleSafeInsets,
    ): BubbleRect? {
        val left = viewport.x + insets.left
        val top = viewport.y + insets.top
        val right = viewport.x + viewport.width - insets.right
        val bottom = viewport.y + viewport.height - insets.bottom
        if (right <= left + FIT_EPSILON || bottom <= top + FIT_EPSILON) return null
        return BubbleRect(left, top, right - left, bottom - top)
    }

    /** 行间内联摆放：上 → 下 → 两侧；任一候选放下即收口，全不落返回 null 交抽屉兜底。 */
    private fun tryInline(
        request: BubblePlacementRequest,
        safe: BubbleRect,
    ): BubbleAnchorOutcome? {
        val anchor = request.anchor
        val panel = request.panel

        above(anchor, panel, safe)?.let { rect ->
            return BubbleAnchorOutcome.PlacedAbove(
                request = request,
                rect = rect,
                edge = AnchorEdge.TOP,
                compensation = zeroCompensation(),
            )
        }
        below(anchor, panel, safe)?.let { rect ->
            return BubbleAnchorOutcome.PlacedBelow(
                request = request,
                rect = rect,
                edge = AnchorEdge.BOTTOM,
                compensation = zeroCompensation(),
            )
        }

        // 两侧次序随排版流向：横排 LTR 先左（已读侧）后右；竖排 RTL 列先右（已读列侧）后左。
        val sideOrder = if (request.flow == ReadingFlow.VERTICAL) {
            listOf(AnchorEdge.RIGHT, AnchorEdge.LEFT)
        } else {
            listOf(AnchorEdge.LEFT, AnchorEdge.RIGHT)
        }
        for (edge in sideOrder) {
            val rect = side(anchor, panel, safe, edge) ?: continue
            return when (edge) {
                AnchorEdge.LEFT -> BubbleAnchorOutcome.PlacedLeft(request, rect, edge, zeroCompensation())
                AnchorEdge.RIGHT -> BubbleAnchorOutcome.PlacedRight(request, rect, edge, zeroCompensation())
                else -> null
            }
        }
        return null
    }

    /** 上方候选：气泡底边距命中顶边 [ANCHOR_GAP_DP]，水平中心对齐命中水平中心。 */
    private fun above(
        anchor: BubbleAnchorRect,
        panel: BubblePanelSize,
        safe: BubbleRect,
    ): BubbleRect? {
        val top = anchor.top - ANCHOR_GAP_DP - panel.height
        if (top < safe.top - FIT_EPSILON) return null
        val left = clampCenter(anchor.centerX(), panel.width, safe.left, safe.right)
        if (left + panel.width > safe.right + FIT_EPSILON) return null
        return BubbleRect(left, top, panel.width, panel.height)
    }

    /** 下方候选：气泡顶边距命中底边 [ANCHOR_GAP_DP]，水平中心对齐命中水平中心。 */
    private fun below(
        anchor: BubbleAnchorRect,
        panel: BubblePanelSize,
        safe: BubbleRect,
    ): BubbleRect? {
        val top = anchor.bottom + ANCHOR_GAP_DP
        if (top + panel.height > safe.bottom + FIT_EPSILON) return null
        val left = clampCenter(anchor.centerX(), panel.width, safe.left, safe.right)
        if (left < safe.left - FIT_EPSILON) return null
        if (left + panel.width > safe.right + FIT_EPSILON) return null
        return BubbleRect(left, top, panel.width, panel.height)
    }

    /** 侧向候选：气口沿水平方向，竖直中心对齐命中竖直中心；[edge] 决定贴哪一侧。 */
    private fun side(
        anchor: BubbleAnchorRect,
        panel: BubblePanelSize,
        safe: BubbleRect,
        edge: AnchorEdge,
    ): BubbleRect? {
        val left = when (edge) {
            AnchorEdge.LEFT -> anchor.left - ANCHOR_GAP_DP - panel.width
            AnchorEdge.RIGHT -> anchor.right + ANCHOR_GAP_DP
            else -> return null
        }
        if (left < safe.left - FIT_EPSILON) return null
        if (left + panel.width > safe.right + FIT_EPSILON) return null
        val top = clampCenter(anchor.centerY(), panel.height, safe.top, safe.bottom)
        if (top < safe.top - FIT_EPSILON) return null
        return BubbleRect(left, top, panel.width, panel.height)
    }

    /**
     * 底部半屏抽屉：宽度取期望宽与可用宽的较小值，高度封顶 [DRAWER_HEIGHT_RATIO]；
     * 命中矩形若被抽屉压住，给出把原文让到抽屉口上方所需的最小纵向补偿量。
     */
    private fun buildDrawer(
        request: BubblePlacementRequest,
        safe: BubbleRect,
    ): BubbleAnchorOutcome {
        val anchor = request.anchor
        val panel = request.panel
        val drawerWidth = min(panel.width, safe.width)
        val drawerHeight = min(panel.height, safe.height * DRAWER_HEIGHT_RATIO)

        if (drawerWidth < MIN_PANEL_WIDTH_DP || drawerHeight < MIN_PANEL_HEIGHT_DP) {
            return unplaceable(request, "底部半屏抽屉容不下最小可用面板（${drawerWidth}dp × ${drawerHeight}dp）")
        }

        val left = clampCenter(anchor.centerX(), drawerWidth, safe.left, safe.right)
        val top = safe.bottom - drawerHeight
        val rect = BubbleRect(left, top, drawerWidth, drawerHeight)

        // 抽屉口留出与锚点同口径的气口；命中底边越过该线才需要让位，补偿量取差值，不额外多滚。
        val clearanceTop = rect.top - ANCHOR_GAP_DP
        val lift = if (anchor.bottom > clearanceTop) anchor.bottom - clearanceTop else 0f
        val compensation = ScrollCompensation(dx = 0f, dy = lift)

        return BubbleAnchorOutcome.BottomSheetDrawer(
            request = request,
            rect = rect,
            drawerHeight = drawerHeight,
            compensation = compensation,
        )
    }

    /** 中心对齐后在可用区间内左右（或上下）夹紧；夹不住由调用方的边界闸判超界。 */
    private fun clampCenter(center: Float, size: Float, lo: Float, hi: Float): Float {
        var start = center - size / 2f
        start = max(lo, min(start, hi - size))
        return start
    }

    private fun zeroCompensation(): ScrollCompensation = ScrollCompensation(0f, 0f)

    private fun unplaceable(
        request: BubblePlacementRequest,
        reason: String,
    ): BubbleAnchorOutcome.Unplaceable =
        BubbleAnchorOutcome.Unplaceable(reason = reason, request = request)
}

/** 命中原文矩形（视口本地坐标，不可变纯数据）。 */
data class BubbleAnchorRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    /** 左边界 x。 */
    val left: Float get() = x

    /** 上边界 y。 */
    val top: Float get() = y

    /** 右边界 x（含宽）。 */
    val right: Float get() = x + width

    /** 下边界 y（含高）。 */
    val bottom: Float get() = y + height

    /** 水平中心 x，供上 / 下摆放对齐箭头。 */
    fun centerX(): Float = x + width / 2f

    /** 竖直中心 y，供左 / 右摆放对齐箭头。 */
    fun centerY(): Float = y + height / 2f

    /** 四个维度皆有限值；非有限输入由裁决闸显式拒绝。 */
    fun isFinite(): Boolean =
        x.isFinite() && y.isFinite() && width.isFinite() && height.isFinite()
}

/** 气泡期望尺寸（dp）；由上层按内容文案估算，本件不改字号、不重排文案。 */
data class BubblePanelSize(
    val width: Float,
    val height: Float,
) {
    /** 宽高皆有限值。 */
    fun isFinite(): Boolean = width.isFinite() && height.isFinite()
}

/** 可视区矩形（含状态栏 / 安全区占用；安全区由 [BubbleSafeInsets] 另注扣减）。 */
data class BubbleViewport(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    /** 四个维度皆有限值。 */
    fun isFinite(): Boolean =
        x.isFinite() && y.isFinite() && width.isFinite() && height.isFinite()
}

/** 平台安全区偏移（dp，上 / 下 / 左 / 右）；零值表示该侧无安全区占用，来源由上层端口注入。 */
data class BubbleSafeInsets(
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float,
) {
    /** 四个维度皆有限值。 */
    fun isFinite(): Boolean =
        top.isFinite() && bottom.isFinite() && left.isFinite() && right.isFinite()
}

/** 排版流向：横排 LTR / 竖排 RTL；决定两侧翻向的优先次序。 */
enum class ReadingFlow {

    /** 横排：行从左向右，两侧先左（已读侧）后右。 */
    HORIZONTAL,

    /** 竖排：列从右向左，两侧先右（已读列侧）后左。 */
    VERTICAL,
}

/** 气泡形态模式：内联气泡 / 底部半屏详情抽屉。 */
enum class PlacementMode {

    /** 内联气泡：贴命中矩形翻向摆放；四边放不下再退底部抽屉。 */
    INLINE_BUBBLE,

    /** 详情半屏：直接进底部半屏抽屉，不占用行间翻向。 */
    DETAIL_SHEET,
}

/** 锚点边：气泡贴在命中矩形的哪一侧；抽屉与不可排布用 [DRAWER] / [NONE]。 */
enum class AnchorEdge {

    /** 气泡在命中矩形上方，箭头朝上对准原字水平中心。 */
    TOP,

    /** 气泡在命中矩形下方，箭头朝下。 */
    BOTTOM,

    /** 气泡在命中矩形左侧，箭头朝左。 */
    LEFT,

    /** 气泡在命中矩形右侧，箭头朝右。 */
    RIGHT,

    /** 底部半屏抽屉，不贴单条锚点边。 */
    DRAWER,

    /** 不可排布：无锚点边。 */
    NONE,
}

/**
 * 滚动补偿量（dp）。[dx] / [dy] 为让原文不被遮所需的最小让位距离；0 表示无需补偿。
 * 符号约定：正值为内容向对应轴向让位的量；关闭时取 [inverse] 回滚。
 */
data class ScrollCompensation(
    val dx: Float,
    val dy: Float,
) {
    /** 逆向量：关闭回滚时按本值反向挪回，与首算补偿逐位抵消。 */
    fun inverse(): ScrollCompensation = ScrollCompensation(-dx, -dy)
}

/** 排布结论矩形（视口本地坐标，不可变）。 */
data class BubbleRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    /** 左边界 x。 */
    val left: Float get() = x

    /** 上边界 y。 */
    val top: Float get() = y

    /** 右边界 x（含宽）。 */
    val right: Float get() = x + width

    /** 下边界 y（含高）。 */
    val bottom: Float get() = y + height
}

/**
 * 排布请求快照（不可变纯数据）。结论分支回带本快照，关闭时原样回传 [BubbleAnchorPlacer.replay]
 * 即可复算；[scrollOffset] 为打开时原文滚动偏移，归上层留存比对，本件不据它改写几何结论。
 */
data class BubblePlacementRequest(
    val anchor: BubbleAnchorRect,
    val panel: BubblePanelSize,
    val viewport: BubbleViewport,
    val insets: BubbleSafeInsets,
    val flow: ReadingFlow,
    val mode: PlacementMode,
    val scrollOffset: ScrollCompensation,
)

/**
 * 排布裁决结论（sealed 六态；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 * 绘制、字号、候选切换与跳转动作不在本件，归后置接线层。
 */
sealed class BubbleAnchorOutcome {

    /** 产生本结论的原始请求快照，供关闭复算与锚点比对。 */
    abstract val request: BubblePlacementRequest

    /** 让原文不被遮所需的最小滚动补偿量；内联摆放通常为零，抽屉态可能非零。 */
    abstract val compensation: ScrollCompensation

    /** 内联·上方：气泡落在命中矩形上方，水平中心对齐。 */
    data class PlacedAbove(
        override val request: BubblePlacementRequest,
        val rect: BubbleRect,
        val edge: AnchorEdge,
        override val compensation: ScrollCompensation,
    ) : BubbleAnchorOutcome()

    /** 内联·下方：上方超界后翻到命中矩形下方。 */
    data class PlacedBelow(
        override val request: BubblePlacementRequest,
        val rect: BubbleRect,
        val edge: AnchorEdge,
        override val compensation: ScrollCompensation,
    ) : BubbleAnchorOutcome()

    /** 内联·左侧：横排已读侧 / 竖排次选侧。 */
    data class PlacedLeft(
        override val request: BubblePlacementRequest,
        val rect: BubbleRect,
        val edge: AnchorEdge,
        override val compensation: ScrollCompensation,
    ) : BubbleAnchorOutcome()

    /** 内联·右侧：横排次选侧 / 竖排已读列侧。 */
    data class PlacedRight(
        override val request: BubblePlacementRequest,
        val rect: BubbleRect,
        val edge: AnchorEdge,
        override val compensation: ScrollCompensation,
    ) : BubbleAnchorOutcome()

    /** 底部半屏抽屉：高度 ≤ 可视可用高 60%，带让位补偿量。 */
    data class BottomSheetDrawer(
        override val request: BubblePlacementRequest,
        val rect: BubbleRect,
        val drawerHeight: Float,
        override val compensation: ScrollCompensation,
    ) : BubbleAnchorOutcome()

    /**
     * 不可排布态：输入非法、安全区占满或抽屉也容不下；带非空原因留痕，不补默认矩形。
     *
     * @param reason 不可排布原因；非空，供上层兜底（查网络 / 生字本等动作归上层）。
     */
    data class Unplaceable(
        val reason: String,
        override val request: BubblePlacementRequest,
    ) : BubbleAnchorOutcome() {
        override val compensation: ScrollCompensation = ScrollCompensation(0f, 0f)
    }
}
