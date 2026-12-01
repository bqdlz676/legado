package io.legado.app.core.host.interact

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 阅读页手势意图判定契约（core 纯 JVM 内核 · 原始指针序列 → 封闭阅读意图）。
 *
 * 〔为什么需要本文件〕阅读页的单击 / 长按 / 拖动 / 双指缩放 / 边缘内滑若由 Compose
 * 手势层各自判一遍，阈值与互斥口径会散落在视觉代码里；本契约把「原始指针事件序列」
 * 收口为一层纯判定：输入不可变采样列表 + 视口规格，输出四态封闭结果，不读全局、
 * 不起定时器、不取随机数、不调平台 API。Compose 手势采集、坐标换算、长按计时挂载、
 * 动画接线归视觉层另单，core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔意图口径〕单击分三支：[GestureIntent.TapPageTurn]（左右页缘翻页）、
 * [GestureIntent.TapMenu]（上下菜单带 / 中区唤菜单）、[GestureIntent.TapPronunciation]
 *（注音夹注命中区点按）；长按 [GestureIntent.LongPressSelect] 起文字选中；拖动分
 * [GestureIntent.DragTurn]（横向翻页）与 [GestureIntent.DragScroll]（纵向滚动）；
 * 双指 [GestureIntent.PinchZoom] 缩放；边缘内滑 [GestureIntent.EdgeSwipeBack] 返回。
 * 翻页方向只带中性符号，横排 / 竖排镜像归接线层解释，core 不把左右写死（与 W40
 * [io.legado.app.core.render.PageTurnMotionContract] 的中性化口径一致）。
 *
 * 〔边界口径·冻结〕空序列、坐标非有限、时间戳倒流、单指序列缺落点、双指间距为 0、
 * 事件数超限、落点越出视口（掌根误触）、三指及以上（多指冲突）、拖拽途中新增触点、
 * 起手抖动折返，均落显式分支 [GestureOutcome.Rejected] /
 * [GestureOutcome.InsufficientData]，不静默降级、不猜默认意图、禁 `null` 兜底。
 * 序列尚未成势（未抬起 / 双指未达缩放阈值）落 [GestureOutcome.Pending]，等更多采样。
 */
object ReadingGestureContract {

    /**
     * 单次指针采样（不可变纯数据；判定函数只读它，不就地改字段）。
     *
     * @param pointerId 触点标识；同一手指全程同一 id，新触点换 id
     * @param x 触点横坐标（视口像素，须有限）
     * @param y 触点纵坐标（视口像素，须有限）
     * @param timestampMillis 采样时刻（毫秒时间戳，单调不减；由入参显式传入，不读时钟）
     * @param phase 指针相位：按下 / 移动 / 抬起 / 系统取消
     */
    data class PointerSample(
        val pointerId: Int,
        val x: Double,
        val y: Double,
        val timestampMillis: Long,
        val phase: PointerPhase,
    )

    /** 指针相位封闭集合；生命周期必须 DOWN → MOVE* → UP / CANCEL，跳阶段按缺落点拒绝。 */
    enum class PointerPhase {
        /** 按下：手势起点，为后续 MOVE / UP 提供落点锚点。 */
        DOWN,

        /** 移动：按下后的轨迹采样；无前置 DOWN 即属序列缺落点。 */
        MOVE,

        /** 抬起：手势终点；单指序列缺 UP 仍在进行中，落 Pending 等待后续采样。 */
        UP,

        /** 系统取消：手势被打断（滚屏拦截 / 遮罩 / 来电等），按显式拒绝处置。 */
        CANCEL,
    }

    /**
     * 视口规格（不可变纯数据；阈值区由接线层按实际版面填入，core 不读平台尺寸）。
     *
     * @param width 视口宽度（像素，须有限且 > 0）
     * @param height 视口高度（像素，须有限且 > 0）
     * @param annotationZone 注音夹注命中区；null = 本视口未登记点按注音区，命中分支不启用
     */
    data class ViewportSpec(
        val width: Double,
        val height: Double,
        val annotationZone: RectZone?,
    )

    /**
     * 矩形命中区（不可变纯数据；闭区间含边界）。
     *
     * @param left 左边界 x
     * @param top 上边界 y
     * @param right 右边界 x（须 ≥ left）
     * @param bottom 下边界 y（须 ≥ top）
     */
    data class RectZone(
        val left: Double,
        val top: Double,
        val right: Double,
        val bottom: Double,
    ) {
        /** 点是否落在闭区间命中区内；越界 / 非有限坐标返回 false，由上层坐标闸另行拒绝。 */
        fun contains(x: Double, y: Double): Boolean =
            x.isFinite() && y.isFinite() && x >= left && x <= right && y >= top && y <= bottom
    }

    /** 翻页方向：中性符号，横排 / 竖排左右镜像归接线层解释（口径同 W40 TurnDirection）。 */
    enum class TurnDirection {
        /** 下翻：朝下一页推进。 */
        FORWARD,

        /** 上翻：回上一页。 */
        BACKWARD,

        /** 中性：位移 / 速度不足以定向。 */
        NEUTRAL,
    }

    /** 滚动方向：纵向拖动的中性符号，上下镜像同样归接线层。 */
    enum class ScrollDirection {
        /** 上滑：内容朝上滚动。 */
        UP,

        /** 下滑：内容朝下滚动。 */
        DOWN,

        /** 中性：纵向位移不足以定向。 */
        NEUTRAL,
    }

    /**
     * 阅读意图封闭集合；每个意图携带定位坐标与必要轨迹量，供接线层落具体动作。
     * [x] / [y] 为判定落点（单击 / 长按取锚点，拖动取末点，缩放取双指中点）。
     */
    sealed interface GestureIntent {
        /** 判定落点横坐标（视口像素）。 */
        val x: Double

        /** 判定落点纵坐标（视口像素）。 */
        val y: Double

        /** 单击翻页：[direction] 为中性翻页方向，镜像归接线层。 */
        data class TapPageTurn(
            val direction: TurnDirection,
            override val x: Double,
            override val y: Double,
        ) : GestureIntent

        /** 单击唤菜单：上下菜单带或中区点按，唤出 / 收起阅读菜单。 */
        data class TapMenu(override val x: Double, override val y: Double) : GestureIntent

        /** 单击注音：命中注音夹注区，点按展开 / 收起注音注释。 */
        data class TapPronunciation(override val x: Double, override val y: Double) : GestureIntent

        /** 长按选中：[holdMillis] 为按下到抬起的驻留时长（毫秒）。 */
        data class LongPressSelect(
            override val x: Double,
            override val y: Double,
            val holdMillis: Long,
        ) : GestureIntent

        /** 横向拖动翻页：[distance] 为锚点到末点的净位移（像素）。 */
        data class DragTurn(
            val direction: TurnDirection,
            override val x: Double,
            override val y: Double,
            val distance: Double,
        ) : GestureIntent

        /** 纵向拖动滚动：[distance] 为锚点到末点的净纵向位移（像素）。 */
        data class DragScroll(
            val direction: ScrollDirection,
            override val x: Double,
            override val y: Double,
            val distance: Double,
        ) : GestureIntent

        /** 双指缩放：[spanRatio] 为末态间距 / 初态间距（>1 放大，<1 缩小）。 */
        data class PinchZoom(
            val spanRatio: Double,
            override val x: Double,
            override val y: Double,
        ) : GestureIntent

        /** 边缘内滑返回：[inwardDistance] 为由边缘向内的位移（像素）。 */
        data class EdgeSwipeBack(
            override val x: Double,
            override val y: Double,
            val inwardDistance: Double,
        ) : GestureIntent
    }

    /**
     * 判定结果封闭四态，禁 null 兜底；每个边界态都带可读理由。
     * [Recognized] 意图已定，[confidence] 为判定置信度（闭区间 [0,1]）；
     * [Pending] 序列尚未成势，继续等更多采样；[Rejected] 误触 / 冲突 / 规格外输入；
     * [InsufficientData] 采样本身不足以起判（空序列等），与 Rejected 区分处置。
     */
    sealed interface GestureOutcome {

        /** 意图识别成功：[intent] 为阅读意图，[confidence] 为置信度 [0,1]。 */
        data class Recognized(val intent: GestureIntent, val confidence: Double) : GestureOutcome

        /** 仍在进行：[reason] 说明在等哪一类后续采样（抬起 / 第二指 / 缩放拉开等）。 */
        data class Pending(val reason: String) : GestureOutcome

        /** 显式拒绝：误触 / 多指冲突 / 规格外输入；[reason] 带拒绝分支与处置方向。 */
        data class Rejected(val reason: String) : GestureOutcome

        /** 数据不足：采样量级 / 完整性不足以起判；[reason] 缺哪类数据可回源核对。 */
        data class InsufficientData(val reason: String) : GestureOutcome
    }

    /** 规则口径（纯函数，规则常量单一来源，供单测逐例核对；禁散落魔法数）。 */
    object Contract {

        /** 单条手势序列事件数上限；超出即按采样失控拒绝，避免无限轨迹拖垮判定。 */
        const val MAX_EVENTS: Int = 256

        /** 点按位移容差（像素）：锚点到末点净位移 ≤ 此值视为未拖动，走单击 / 长按通道。 */
        const val TAP_SLOP_PX: Double = 12.0

        /** 长按驻留时长阈值（毫秒）：点按位移内驻留 ≥ 此值判长按选中，不足判单击。 */
        const val LONG_PRESS_MILLIS: Long = 500L

        /** 边缘起手带宽（像素）：落点距左边缘 ≤ 此值才具备边缘内滑返回资格。 */
        const val EDGE_BAND_PX: Double = 24.0

        /** 边缘内滑最小位移（像素）：由边缘向内位移 ≥ 此值才判返回，不足退回拖动通道。 */
        const val EDGE_SWIPE_MIN_PX: Double = 48.0

        /** 上下菜单带占视口高度比例：点 y 落入顶部 / 底部此带宽内判唤菜单。 */
        const val MENU_BAND_RATIO: Double = 0.12

        /** 翻页页缘占视口宽度比例：点 x 落入左 / 右此比例条带判翻页，中区判唤菜单。 */
        const val PAGE_ZONE_RATIO: Double = 0.34

        /** 双指缩放判据：末态间距相对初态间距变化比例 ≥ 此值才判缩放，不足继续悬置。 */
        const val PINCH_MIN_RATIO: Double = 0.15

        /** 起手抖动折返次数：前 [JITTER_WINDOW_MILLIS] 内方向折返 ≥ 此值且净位移极小，按误触抑制。 */
        const val JITTER_REVERSALS: Int = 3

        /** 抖动观察窗（毫秒）：只统计手势起手这段时间内的折返，后续稳定轨迹不计。 */
        const val JITTER_WINDOW_MILLIS: Long = 120L

        /** 单击识别置信度：轨迹干净、区带明确时取此基线。 */
        const val CONFIDENCE_TAP: Double = 0.95

        /** 长按识别置信度：驻留时长达标，容差略低于单击。 */
        const val CONFIDENCE_LONG_PRESS: Double = 0.90

        /** 拖动识别置信度：位移已出容差，但方向 / 通道仍可能被接线层再校正。 */
        const val CONFIDENCE_DRAG: Double = 0.85

        /** 双指缩放识别置信度：双指轨迹配合度由接线层二次确认。 */
        const val CONFIDENCE_PINCH: Double = 0.80

        /** 边缘内滑识别置信度：边缘带宽与内滑位移双达标，置信度接近单击。 */
        const val CONFIDENCE_EDGE: Double = 0.90
    }

    /**
     * 纯函数判定：采样序列 + 视口规格 → 封闭结果。
     *
     * 闸别顺序（前置闸命中即返回，不继续向下折算）：
     * ① 空序列 → 数据不足；② 事件数超限 → 拒绝；③ 坐标非有限 → 拒绝；
     * ④ 时间戳倒流 → 拒绝；⑤ 视口规格非法 → 拒绝；⑥ 生命周期缺落点 → 拒绝；
     * ⑦ 落点越出视口（掌根误触）→ 拒绝；⑧ 触点数分流：≥3 多指冲突、2 指缩放通道、
     * 1 指单击 / 长按 / 拖动 / 边缘通道；通道内再做抖动抑制与成势裁决。
     */
    fun recognize(
        events: List<PointerSample>,
        viewport: ViewportSpec,
    ): GestureOutcome {
        if (events.isEmpty()) {
            return GestureOutcome.InsufficientData(
                "事件序列为空：无指针采样可判定；须接线层至少补一个 DOWN 采样",
            )
        }
        if (events.size > Contract.MAX_EVENTS) {
            return GestureOutcome.Rejected(
                "事件数超限：${events.size} > ${Contract.MAX_EVENTS}，采样失控；须接线层节流后再提交",
            )
        }
        events.firstOrNull { !it.x.isFinite() || !it.y.isFinite() }?.let { bad ->
            return GestureOutcome.Rejected(
                "坐标非有限（NaN / ±Infinity）：pointer=${bad.pointerId} " +
                    "x=${bad.x} y=${bad.y}；须上层补有效采样，不参与意图折算",
            )
        }
        val firstBackward = events.zipWithNext().firstOrNull { (a, b) ->
            b.timestampMillis < a.timestampMillis
        }
        if (firstBackward != null) {
            return GestureOutcome.Rejected(
                "时间戳倒流：t=${firstBackward.second.timestampMillis} 早于前一帧 " +
                    "${firstBackward.first.timestampMillis}；轨迹只能沿时间向前判定",
            )
        }
        if (!viewport.width.isFinite() || viewport.width <= 0.0 ||
            !viewport.height.isFinite() || viewport.height <= 0.0
        ) {
            return GestureOutcome.Rejected(
                "视口规格非法：width=${viewport.width} height=${viewport.height}；须有限且 > 0",
            )
        }

        val landedIds = mutableSetOf<Int>()
        for (event in events) {
            when (event.phase) {
                PointerPhase.DOWN -> landedIds.add(event.pointerId)
                PointerPhase.MOVE, PointerPhase.UP, PointerPhase.CANCEL ->
                    if (event.pointerId !in landedIds) {
                        return GestureOutcome.Rejected(
                            "单指序列缺落点：pointer=${event.pointerId} 在 DOWN 之前收到 " +
                                "${event.phase}；须先补按下锚点",
                        )
                    }
            }
        }

        for (event in events) {
            val outside = event.x < 0.0 || event.x > viewport.width ||
                event.y < 0.0 || event.y > viewport.height
            if (outside) {
                return GestureOutcome.Rejected(
                    "掌根误触：pointer=${event.pointerId} 落点越出视口 " +
                        "(x=${event.x}, y=${event.y}, 视口 ${viewport.width}×${viewport.height})；" +
                        "按边缘 / 掌根接触抑制，不出阅读意图",
                )
            }
        }

        val pointerIds = events.map { it.pointerId }.toSet()
        if (pointerIds.size >= 3) {
            return GestureOutcome.Rejected(
                "多指冲突：同屏触点 ${pointerIds.size} 个（${pointerIds.sorted()}）；" +
                    "阅读页只受理单指 / 双指通道，第三指按误触抑制",
            )
        }

        return when (pointerIds.size) {
            2 -> recognizeTwoFinger(events, viewport)
            1 -> recognizeSingleFinger(events, viewport)
            else -> GestureOutcome.InsufficientData(
                "触点标识缺失：序列内无有效 pointerId 可归属",
            )
        }
    }

    /** 单指通道：未抬起 → Pending；系统取消 → 拒绝；成势后按抖动 / 长按 / 拖动 / 边缘 / 单击裁决。 */
    private fun recognizeSingleFinger(
        events: List<PointerSample>,
        viewport: ViewportSpec,
    ): GestureOutcome {
        val anchor = events.first { it.phase == PointerPhase.DOWN }
        val last = events.last()

        if (last.phase == PointerPhase.CANCEL) {
            return GestureOutcome.Rejected(
                "手势被系统取消：pointer=${anchor.pointerId} 收到 CANCEL；不出阅读意图",
            )
        }
        if (last.phase != PointerPhase.UP) {
            return GestureOutcome.Pending(
                "手势未抬起：pointer=${anchor.pointerId} 仍在 ${last.phase} 相位，" +
                    "缺落点 UP；继续等待后续采样",
            )
        }

        val dx = last.x - anchor.x
        val dy = last.y - anchor.y
        val netDistance = hypot(dx, dy)
        val holdMillis = last.timestampMillis - anchor.timestampMillis

        if (isJitter(events, anchor.pointerId, netDistance)) {
            return GestureOutcome.Rejected(
                "起手抖动抑制：前 ${Contract.JITTER_WINDOW_MILLIS}ms 内方向折返 " +
                    "≥ ${Contract.JITTER_REVERSALS} 次且净位移 ${netDistance}px 未出点按容差；" +
                    "按手抖 / 误触抑制，不出阅读意图",
            )
        }

        if (netDistance <= Contract.TAP_SLOP_PX) {
            return if (holdMillis >= Contract.LONG_PRESS_MILLIS) {
                GestureOutcome.Recognized(
                    intent = GestureIntent.LongPressSelect(
                        x = anchor.x,
                        y = anchor.y,
                        holdMillis = holdMillis,
                    ),
                    confidence = Contract.CONFIDENCE_LONG_PRESS,
                )
            } else {
                classifyTap(anchor.x, anchor.y, viewport)
            }
        }

        if (isEdgeSwipeBack(anchor, last, viewport)) {
            return GestureOutcome.Recognized(
                intent = GestureIntent.EdgeSwipeBack(
                    x = last.x,
                    y = last.y,
                    inwardDistance = last.x - anchor.x,
                ),
                confidence = Contract.CONFIDENCE_EDGE,
            )
        }

        return if (abs(dx) >= abs(dy)) {
            val direction = if (dx < 0.0) TurnDirection.FORWARD else TurnDirection.BACKWARD
            GestureOutcome.Recognized(
                intent = GestureIntent.DragTurn(
                    direction = direction,
                    x = last.x,
                    y = last.y,
                    distance = netDistance,
                ),
                confidence = Contract.CONFIDENCE_DRAG,
            )
        } else {
            val direction = if (dy < 0.0) ScrollDirection.UP else ScrollDirection.DOWN
            GestureOutcome.Recognized(
                intent = GestureIntent.DragScroll(
                    direction = direction,
                    x = last.x,
                    y = last.y,
                    distance = abs(dy),
                ),
                confidence = Contract.CONFIDENCE_DRAG,
            )
        }
    }

    /** 双指通道：先查拖拽途中新增触点冲突，再查间距为 0，最后按间距变化比例裁决缩放。 */
    private fun recognizeTwoFinger(
        events: List<PointerSample>,
        viewport: ViewportSpec,
    ): GestureOutcome {
        val byPointer = events.groupBy { it.pointerId }
        val firstId = byPointer.keys.min()
        val secondId = byPointer.keys.max()
        val firstPath = byPointer.getValue(firstId)
        val secondPath = byPointer.getValue(secondId)

        val secondDown = secondPath.first { it.phase == PointerPhase.DOWN }
        val firstBeforeSecond = firstPath.filter { it.timestampMillis <= secondDown.timestampMillis }
        if (firstBeforeSecond.size >= 2) {
            val firstAnchor = firstPath.first { it.phase == PointerPhase.DOWN }
            val firstBeforeLast = firstBeforeSecond.last()
            if (hypot(firstBeforeLast.x - firstAnchor.x, firstBeforeLast.y - firstAnchor.y) >
                Contract.TAP_SLOP_PX
            ) {
                return GestureOutcome.Rejected(
                    "多指冲突：pointer=$firstId 已拖出点按容差后 pointer=$secondId 才落下；" +
                        "拖拽通道不得中途并入第二指，按冲突抑制",
                )
            }
        }

        val firstAnchor = firstPath.first { it.phase == PointerPhase.DOWN }
        val secondAnchor = secondPath.first { it.phase == PointerPhase.DOWN }
        val anchorSpan = hypot(secondAnchor.x - firstAnchor.x, secondAnchor.y - firstAnchor.y)
        if (anchorSpan == 0.0) {
            return GestureOutcome.Rejected(
                "双指间距为 0：两指按下落点重合 (${firstAnchor.x}, ${firstAnchor.y})；" +
                    "无法求解缩放轴线，按误触抑制",
            )
        }

        val firstLast = firstPath.last()
        val secondLast = secondPath.last()
        val finalSpan = hypot(secondLast.x - firstLast.x, secondLast.y - firstLast.y)
        if (finalSpan == 0.0) {
            return GestureOutcome.Rejected(
                "双指间距为 0：末态两指重合 (${firstLast.x}, ${firstLast.y})；" +
                    "缩放间距不得收缩到零，按误触抑制",
            )
        }
        if (firstLast.phase != PointerPhase.UP || secondLast.phase != PointerPhase.UP) {
            return GestureOutcome.Pending(
                "双指未齐抬：pointer=$firstId 末态 ${firstLast.phase}，" +
                    "pointer=$secondId 末态 ${secondLast.phase}；继续等待双指抬起",
            )
        }

        val ratio = finalSpan / anchorSpan
        if (!ratio.isFinite() || abs(1.0 - ratio) < Contract.PINCH_MIN_RATIO) {
            return GestureOutcome.Pending(
                "双指间距未达缩放阈值：间距比 $ratio（初态 $anchorSpan px，末态 $finalSpan px）；" +
                    "继续等待双指拉开 / 捏合",
            )
        }

        val centerX = (firstLast.x + secondLast.x) / 2.0
        val centerY = (firstLast.y + secondLast.y) / 2.0
        return GestureOutcome.Recognized(
            intent = GestureIntent.PinchZoom(spanRatio = ratio, x = centerX, y = centerY),
            confidence = Contract.CONFIDENCE_PINCH,
        )
    }

    /** 单击区带裁决：注音命中区优先，其次上下菜单带，再分左右翻页条带，中区唤菜单。 */
    private fun classifyTap(
        x: Double,
        y: Double,
        viewport: ViewportSpec,
    ): GestureOutcome {
        viewport.annotationZone?.let { zone ->
            if (zone.contains(x, y)) {
                return GestureOutcome.Recognized(
                    intent = GestureIntent.TapPronunciation(x = x, y = y),
                    confidence = Contract.CONFIDENCE_TAP,
                )
            }
        }
        val menuBand = viewport.height * Contract.MENU_BAND_RATIO
        if (y <= menuBand || y >= viewport.height - menuBand) {
            return GestureOutcome.Recognized(
                intent = GestureIntent.TapMenu(x = x, y = y),
                confidence = Contract.CONFIDENCE_TAP,
            )
        }
        val pageBand = viewport.width * Contract.PAGE_ZONE_RATIO
        val direction = when {
            x <= pageBand -> TurnDirection.BACKWARD
            x >= viewport.width - pageBand -> TurnDirection.FORWARD
            else -> TurnDirection.NEUTRAL
        }
        return if (direction == TurnDirection.NEUTRAL) {
            GestureOutcome.Recognized(
                intent = GestureIntent.TapMenu(x = x, y = y),
                confidence = Contract.CONFIDENCE_TAP,
            )
        } else {
            GestureOutcome.Recognized(
                intent = GestureIntent.TapPageTurn(direction = direction, x = x, y = y),
                confidence = Contract.CONFIDENCE_TAP,
            )
        }
    }

    /** 边缘内滑判据：左边缘带宽起手 + 横向内移达最小位移 + 横向主导（纵向不抢通道）。 */
    private fun isEdgeSwipeBack(
        anchor: PointerSample,
        last: PointerSample,
        viewport: ViewportSpec,
    ): Boolean {
        val nearLeftEdge = anchor.x <= Contract.EDGE_BAND_PX
        val inward = last.x - anchor.x
        val horizontalDominant = abs(last.x - anchor.x) >= abs(last.y - anchor.y)
        return nearLeftEdge && inward >= Contract.EDGE_SWIPE_MIN_PX && horizontalDominant &&
            anchor.x < viewport.width
    }

    /**
     * 起手抖动检测：观察窗内轨迹按横轴位移符号统计折返；折返达阈值且净位移仍在点按容差内，
     * 判为手抖误触。纵向抖动同样映射到横轴符号判断（横向 / 纵向任一方向反复拉锯均可识别）。
     */
    private fun isJitter(
        events: List<PointerSample>,
        pointerId: Int,
        netDistance: Double,
    ): Boolean {
        val path = events.filter { it.pointerId == pointerId && it.phase != PointerPhase.DOWN }
        if (path.size < Contract.JITTER_REVERSALS + 1) return false
        val windowStart = events.first { it.pointerId == pointerId }.timestampMillis
        val deltas = mutableListOf<Double>()
        var prev = events.first { it.pointerId == pointerId }
        for (event in path) {
            if (event.timestampMillis - windowStart > Contract.JITTER_WINDOW_MILLIS) break
            deltas.add(event.x - prev.x)
            prev = event
        }
        var reversals = 0
        var prevSign = 0
        for (delta in deltas) {
            val sign = when {
                delta > 0.0 -> 1
                delta < 0.0 -> -1
                else -> 0
            }
            if (sign != 0 && prevSign != 0 && sign != prevSign) reversals += 1
            if (sign != 0) prevSign = sign
        }
        return reversals >= Contract.JITTER_REVERSALS && netDistance <= Contract.TAP_SLOP_PX * 2.0
    }
}
