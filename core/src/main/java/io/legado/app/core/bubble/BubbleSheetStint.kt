package io.legado.app.core.bubble

/**
 * 气泡「半屏抽屉态生命周期裁决」纯 JVM 内核（气泡交互柱第五件；A 段纯新增，只落状态迁移
 * 裁决，不做几何、不画、不发请求）。
 *
 * 〔规格回源〕唯一来源 `docs/落文-规格切片/切片-02-气泡协议.md`：
 *  - :21「关闭：滚动、翻页、点空白 → 气泡消失，不留任何残余状态」；
 *  - :21「半屏 sheet：详情占屏 ≤ 60%，原文自动滚到不被遮的位置；关闭后滚动位置与文字
 *    一字不差」；
 *  - :27「返回后位置不丢、不重排」；
 *  - :26「底部半屏 sheet，原文永远在场」。
 * 半屏 60% 上限同时回源 `docs/落文-规格切片/切片-11-半屏Sheet.md:18`（Sheet 最大高度 =
 * 屏幕 × 60%）；关闭一字不差同时回源 `切片-11:32`（5.4 关闭后阅读位置、滚动位置、下划线
 * 状态一字不差，验收铁律）。
 *
 * 〔职责边界〕本件只回答「半屏态何时进、何时出、跨页 / 切书 / 旋转时怎么处理、放不下先砍
 * 哪一段」：吃当前态 + 触发来源 + 语境快照，出密封迁移结论。排布几何（矩形 / 气口 / 让位
 * 补偿量数值）归 [BubbleAnchorPlacer]，本件不构造 [BubbleAnchorRect]、不自算补偿向量；
 * 气泡字段内容与四类动作归 [BubbleContent]，本件不查词表、不重排文案。
 *
 * 〔唯一关闭来源〕开合 / 进出抽屉的决策只有本件这一个裁决点：上层视觉、手势、返回栈只允许
 * 把触发交回 [arbitrate]，不许自行关气泡或自行改态；[BubbleAnchorPlacer] 只算这一帧该摆
 * 在哪，不决定开合；[BubbleContent] 只装字段，不决定态。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；不依赖 Android / Compose / 时钟 / 随机；同输入两次
 * 裁决逐字段相等。非法输入落 [StintDecision.Invalid] 封闭分支，禁 `null` 兜底、禁静默降级。
 */
object BubbleSheetStint {

    /**
     * 半屏抽屉高度占可视可用高的上限。不另立常数：复用 [BubbleAnchorPlacer.DRAWER_HEIGHT_RATIO]，
     * 60% 口径单源在排布件，本件只引用，避免两份 0.60 漂移。
     */
    const val SHEET_HEIGHT_RATIO: Float = BubbleAnchorPlacer.DRAWER_HEIGHT_RATIO

    /** 容量装配浮点容差（dp）：恰好压预算线不算溢出，避免临界值被误判裁剪。 */
    private const val FIT_EPSILON: Float = 1e-6f

    /**
     * 生命周期裁决入口（纯函数：不改入参、不持有可变状态、不抛受检异常）。
     *
     * 裁决优先级（冻结，高者先收口）：切书 / 切章强制还原 → 翻页 / 滚动关闭 → 横竖屏切换
     * 保留待复算 → 触发来源迁移。返回键在同帧另有下滑手势时优先（[StintRequest.gestureAlsoActive]
     * 仅作留痕，不改写返回键分支）。
     *
     * @param request 裁决请求快照：当前态、触发、锚点身份、可用高度、滚动位置、旋转 / 朗读 /
     *   切书章 / 翻页标志、抽屉字段容量探测。
     * @return 密封结论七分支：[StintDecision.Kept] / [StintDecision.Opened] /
     *   [StintDecision.Expanded] / [StintDecision.Reanchored] / [StintDecision.Closed] /
     *   [StintDecision.ForcedReset] / [StintDecision.Invalid]。
     */
    fun arbitrate(request: StintRequest): StintDecision {
        // 边界闸：可用高度非有限或非正，不进任何迁移分支；几何尺寸合法性另归排布件复核。
        if (!request.usableHeight.isFinite() || request.usableHeight <= 0f) {
            return invalid(request, "半屏可用高度非法：非有限值或非正（${request.usableHeight}）")
        }

        // 覆盖一：切书 / 切章——强制关闭并还原，旧锚点快照释放，不许残留旧气泡 / 旧抽屉。
        if (request.bookOrChapterChanged) {
            return forcedReset(request)
        }

        // 覆盖二：翻页 / 滚动——切片 :21 明写气泡消失、不留残余；旧锚点随页失效，不回滚到旧位置。
        if (request.pageTurned) {
            return closedPlain(request, "翻页 / 滚动：按切片-02:21 气泡消失，不留残余状态")
        }

        // 覆盖三：横竖屏切换——态与原文锚点身份保留，几何矩形交排布件按新视口 replay 复算；
        // 兜底理由：旋转不改阅读位置，收起会丢上下文（:26 原文永远在场），故不收起。
        if (request.orientationChanged) {
            return keptReplayable(request)
        }

        return when (request.current) {
            SheetState.CLOSED -> fromClosed(request)
            SheetState.INLINE_BUBBLE -> fromInline(request)
            SheetState.DETAIL_SHEET -> fromSheet(request)
        }
    }

    // ---- 委托排布件：本件不自算几何 / 补偿 / 锚点比对 ----

    /** 关闭复原重算：委托 [BubbleAnchorPlacer.replay]，按留存请求原样回传复算。 */
    fun replayForRestore(request: BubblePlacementRequest): BubbleAnchorOutcome =
        BubbleAnchorPlacer.replay(request)

    /** 关闭回滚补偿：委托 [BubbleAnchorPlacer.inverseCompensation]，本件不自算向量。 */
    fun restoreCompensation(outcome: BubbleAnchorOutcome): ScrollCompensation =
        BubbleAnchorPlacer.inverseCompensation(outcome)

    /** 锚点复原比对：委托 [BubbleAnchorPlacer.sameAnchor]，四字段逐一相等才算一字不差。 */
    fun anchorRestored(a: BubbleAnchorRect, b: BubbleAnchorRect): Boolean =
        BubbleAnchorPlacer.sameAnchor(a, b)

    // ---- 三态迁移 ----

    /** 关闭态：点短词出贴字气泡，点长词进抽屉；其余触发无对象，保持关闭。 */
    private fun fromClosed(request: StintRequest): StintDecision = when (request.trigger) {
        SheetTrigger.TAP_SHORT_CONTENT -> openInline(request)
        SheetTrigger.TAP_LONG_CONTENT -> openSheetOrFallback(request)
        SheetTrigger.SECONDARY_TAP_EXPAND ->
            keptPlain(request, "无贴字气泡可上滑展开，保持关闭")
        SheetTrigger.BACK_PRESSED ->
            closedPlain(request, "关闭态返回键不吞并，交还宿主返回栈")
        SheetTrigger.SWIPE_DOWN ->
            closedPlain(request, "关闭态下滑无对象，保持关闭")
        SheetTrigger.TAP_SCRIM ->
            closedPlain(request, "关闭态点空白，保持关闭")
    }

    /** 贴字气泡态：二次点 / 长内容进抽屉；返回键 / 下滑 / 点空白关闭还原；换词重锚。 */
    private fun fromInline(request: StintRequest): StintDecision = when (request.trigger) {
        SheetTrigger.BACK_PRESSED ->
            closedRestored(request, consumeBack = true, "返回键优先于下滑手势，吞并返回栈并关闭还原")
        SheetTrigger.SWIPE_DOWN ->
            closedRestored(request, consumeBack = false, "下滑手势关闭并还原")
        SheetTrigger.TAP_SCRIM ->
            closedRestored(request, consumeBack = false, "点空白关闭并还原")
        SheetTrigger.SECONDARY_TAP_EXPAND ->
            expandToSheet(request)
        SheetTrigger.TAP_SHORT_CONTENT ->
            if (request.anchor?.sameAs(request.incomingAnchor) ?: false) {
                keptPlain(request, "重复点同一词：贴字气泡原位保持，不叠加第二个气泡 / 半屏")
            } else {
                reanchor(request, SheetState.INLINE_BUBBLE, "点到另一短词：旧锚点还原后按新锚点出贴字气泡")
            }
        SheetTrigger.TAP_LONG_CONTENT ->
            if (request.anchor?.sameAs(request.incomingAnchor) ?: false) {
                expandToSheet(request)
            } else {
                reanchor(request, SheetState.DETAIL_SHEET, "点到另一长内容：旧锚点还原后按新锚点进半屏抽屉")
            }
    }

    /** 半屏抽屉态：返回键 / 下滑 / 点空白关闭还原；二次点幂等；换词先还原旧锚点再落新态。 */
    private fun fromSheet(request: StintRequest): StintDecision = when (request.trigger) {
        SheetTrigger.BACK_PRESSED ->
            closedRestored(request, consumeBack = true, "返回键优先于下滑手势，吞并返回栈并关闭还原")
        SheetTrigger.SWIPE_DOWN ->
            closedRestored(request, consumeBack = false, "下滑手势关闭并还原")
        SheetTrigger.TAP_SCRIM ->
            closedRestored(request, consumeBack = false, "点空白关闭并还原")
        SheetTrigger.SECONDARY_TAP_EXPAND ->
            keptPlain(request, "已在半屏抽屉：上滑幂等，不叠加第二个抽屉")
        SheetTrigger.TAP_SHORT_CONTENT ->
            if (request.anchor?.sameAs(request.incomingAnchor) ?: false) {
                keptPlain(request, "重复点同一词：抽屉原位保持，不叠加第二个半屏")
            } else {
                reanchor(request, SheetState.INLINE_BUBBLE, "抽屉内点到另一短词：旧锚点还原后按新锚点回落贴字气泡")
            }
        SheetTrigger.TAP_LONG_CONTENT ->
            if (request.anchor?.sameAs(request.incomingAnchor) ?: false) {
                keptPlain(request, "重复点同一长内容：抽屉原位保持，不叠加第二个半屏")
            } else {
                reanchor(request, SheetState.DETAIL_SHEET, "抽屉内点到另一长内容：旧锚点还原后按新锚点进抽屉")
            }
    }

    // ---- 分支构造 ----

    /** 关闭 → 贴字气泡；新锚点缺失属上层注入缺陷，落 Invalid 不凭空开泡。 */
    private fun openInline(request: StintRequest): StintDecision {
        val anchor = request.incomingAnchor ?: return invalid(request, "点短内容触发缺新锚点身份，不凭空开贴字气泡")
        return StintDecision.Opened(
            next = SheetState.INLINE_BUBBLE,
            anchor = anchor,
            retention = AnchorRetention.REPLAYABLE,
            actions = emptyList(),
            layout = plainLayout(request),
            consumeBack = false,
            reason = "点短内容：出贴字气泡；排布几何交 BubbleAnchorPlacer",
        )
    }

    /** 关闭 → 半屏抽屉；标题段放不下时降级贴字气泡，不硬开无标题抽屉。 */
    private fun openSheetOrFallback(request: StintRequest): StintDecision {
        val anchor = request.incomingAnchor ?: return invalid(request, "点长内容触发缺新锚点身份，不凭空开半屏抽屉")
        val layout = layoutFor(request)
        if (!layout.headlineKept) {
            return StintDecision.Opened(
                next = SheetState.INLINE_BUBBLE,
                anchor = anchor,
                retention = AnchorRetention.REPLAYABLE,
                actions = emptyList(),
                layout = layout,
                consumeBack = false,
                reason = "抽屉标题段放不下：降级贴字气泡；进抽屉的容量排布交排布件复核",
            )
        }
        return StintDecision.Opened(
            next = SheetState.DETAIL_SHEET,
            anchor = anchor,
            retention = AnchorRetention.REPLAYABLE,
            actions = openActions(request),
            layout = layout,
            consumeBack = false,
            reason = "点长内容：进半屏抽屉；滚动补偿量与抽屉矩形交 BubbleAnchorPlacer",
        )
    }

    /** 贴字气泡 → 半屏抽屉（二次点上滑 / 同词长内容）。 */
    private fun expandToSheet(request: StintRequest): StintDecision {
        val layout = layoutFor(request)
        if (!layout.headlineKept) {
            return StintDecision.Kept(
                next = SheetState.INLINE_BUBBLE,
                anchor = request.anchor,
                retention = AnchorRetention.HELD,
                actions = emptyList(),
                layout = layout,
                consumeBack = false,
                reason = "抽屉标题段放不下：贴字气泡原位保持，不硬升级抽屉",
            )
        }
        return StintDecision.Expanded(
            next = SheetState.DETAIL_SHEET,
            anchor = request.anchor,
            retention = AnchorRetention.REPLAYABLE,
            actions = openActions(request),
            layout = layout,
            consumeBack = false,
            reason = "二次点上滑：贴字气泡升级半屏抽屉；补偿量交排布件",
        )
    }

    /** 换词重锚：先还原旧锚点（逆补偿 + replay 比对），再按新锚点出目标态并让位补偿。 */
    private fun reanchor(request: StintRequest, next: SheetState, reason: String): StintDecision {
        val anchor = request.incomingAnchor ?: return invalid(request, "换词触发缺新锚点身份，不重锚")
        val actions = mutableListOf<UpperAction>(UpperAction.RestoreOriginal, UpperAction.CompensateScroll)
        if (request.reading) actions += UpperAction.PauseReading
        return StintDecision.Reanchored(
            next = next,
            anchor = anchor,
            retention = AnchorRetention.REPLAYABLE,
            actions = actions.toList(),
            layout = if (next == SheetState.DETAIL_SHEET) layoutFor(request) else plainLayout(request),
            consumeBack = false,
            reason = reason,
        )
    }

    /** 关闭并还原：回滚打开时的让位补偿、replay 复算锚点比对；朗读中先暂停。 */
    private fun closedRestored(request: StintRequest, consumeBack: Boolean, reason: String): StintDecision {
        val actions = mutableListOf<UpperAction>(UpperAction.RestoreOriginal)
        if (request.reading) actions += UpperAction.PauseReading
        return StintDecision.Closed(
            next = SheetState.CLOSED,
            anchor = null,
            retention = AnchorRetention.RELEASED,
            actions = actions.toList(),
            layout = plainLayout(request),
            consumeBack = consumeBack,
            reason = reason,
        )
    }

    /** 关闭不留还原：关闭态无对象 / 翻页滚动后旧位置已失效，快照直接释放。 */
    private fun closedPlain(request: StintRequest, reason: String): StintDecision =
        StintDecision.Closed(
            next = SheetState.CLOSED,
            anchor = null,
            retention = AnchorRetention.RELEASED,
            actions = emptyList(),
            layout = plainLayout(request),
            consumeBack = false,
            reason = reason,
        )

    /** 态原样保持：锚点快照留存，不触发补偿 / 还原。 */
    private fun keptPlain(request: StintRequest, reason: String): StintDecision =
        StintDecision.Kept(
            next = request.current,
            anchor = request.anchor,
            retention = AnchorRetention.HELD,
            actions = emptyList(),
            layout = if (request.current == SheetState.DETAIL_SHEET) layoutFor(request) else plainLayout(request),
            consumeBack = false,
            reason = reason,
        )

    /** 横竖屏切换保持态：锚点身份留存待 replay 复算，几何矩形不沿用上一帧。 */
    private fun keptReplayable(request: StintRequest): StintDecision =
        StintDecision.Kept(
            next = request.current,
            anchor = request.anchor,
            retention = AnchorRetention.REPLAYABLE,
            actions = emptyList(),
            layout = if (request.current == SheetState.DETAIL_SHEET) layoutFor(request) else plainLayout(request),
            consumeBack = false,
            reason = "横竖屏切换：态与原文锚点身份保留；几何矩形待 BubbleAnchorPlacer.replay 按新视口复算",
        )

    /** 切书 / 切章强制还原：唯一硬性关闭路径之一，旧锚点全释放，朗读随之一并暂停。 */
    private fun forcedReset(request: StintRequest): StintDecision {
        val actions = mutableListOf<UpperAction>(UpperAction.RestoreOriginal)
        if (request.reading) actions += UpperAction.PauseReading
        return StintDecision.ForcedReset(
            next = SheetState.CLOSED,
            anchor = null,
            retention = AnchorRetention.RELEASED,
            actions = actions.toList(),
            layout = plainLayout(request),
            consumeBack = false,
            reason = "切书 / 切章：强制关闭并还原，旧气泡 / 抽屉 / 锚点快照全部释放，不许残留",
        )
    }

    /** 非法输入：落封闭 Invalid 分支，next 关闭、锚点释放、无动作，不补默认态。 */
    private fun invalid(request: StintRequest, reason: String): StintDecision =
        StintDecision.Invalid(
            next = SheetState.CLOSED,
            anchor = null,
            retention = AnchorRetention.RELEASED,
            actions = emptyList(),
            layout = plainLayout(request),
            consumeBack = false,
            reason = reason,
        )

    // ---- 抽屉字段容量装配 ----

    /**
     * 抽屉字段裁剪裁决：按固定保留优先级逐段装配预算；放不下的段进裁剪清单，裁剪顺序即
     * 最可牺牲者在前。优先级唯一，禁按文案长短 / 字数临场调换。
     */
    private fun layoutFor(request: StintRequest): FieldLayout {
        val budget = request.usableHeight * SHEET_HEIGHT_RATIO
        val retained = mutableListOf<SheetSegment>()
        val pruned = mutableListOf<SheetSegment>()
        var spent = 0f
        for (segment in SheetSegment.retentionOrder) {
            val probe = request.segments.firstOrNull { it.segment == segment }
            if (probe == null || !probe.present || !probe.estimatedHeight.isFinite() ||
                probe.estimatedHeight <= 0f
            ) {
                continue
            }
            if (spent + probe.estimatedHeight <= budget + FIT_EPSILON) {
                retained += segment
                spent += probe.estimatedHeight
            } else {
                pruned += segment
            }
        }
        return FieldLayout(
            availableHeight = budget,
            retained = retained.toList(),
            pruned = pruned.asReversed(),
            headlineKept = retained.contains(SheetSegment.HEADLINE),
            applicable = true,
            reason = "抽屉预算 = 可用高 × 60%；保留优先级 HEADLINE → DETAIL → ACTIONS → CANDIDATES → BODY → SOURCE → PHONETIC",
        )
    }

    /** 非抽屉态的空布局：applicable=false，上层不得按 retained / pruned 渲染抽屉字段。 */
    private fun plainLayout(request: StintRequest): FieldLayout =
        FieldLayout(
            availableHeight = request.usableHeight * SHEET_HEIGHT_RATIO,
            retained = emptyList(),
            pruned = emptyList(),
            headlineKept = false,
            applicable = false,
            reason = "非半屏态，不排抽屉字段",
        )

    /** 进抽屉动作集：滚动补偿让位；朗读中先暂停，避免朗读越过被遮句。 */
    private fun openActions(request: StintRequest): List<UpperAction> {
        val actions = mutableListOf<UpperAction>(UpperAction.CompensateScroll)
        if (request.reading) actions += UpperAction.PauseReading
        return actions.toList()
    }

}

// ---- 状态 / 触发 / 锚点身份 ----

/** 气泡三态：贴字气泡 / 半屏抽屉 / 已关闭。 */
enum class SheetState {

    /** 贴字气泡：行间短泡，承载 2~3 行释义。 */
    INLINE_BUBBLE,

    /** 半屏抽屉：底部详情 sheet，高度 ≤ 可用高 60%。 */
    DETAIL_SHEET,

    /** 已关闭：不占用交互层，锚点快照已释放或待重开。 */
    CLOSED,
}

/** 六种触发来源；封闭集合，上层手势 / 返回栈只允许翻译成本枚举。 */
enum class SheetTrigger {

    /** 点短内容：释义一两行可由贴字气泡承载。 */
    TAP_SHORT_CONTENT,

    /** 点长内容：需完整 detail 进半屏抽屉。 */
    TAP_LONG_CONTENT,

    /** 二次点上滑：贴字气泡上再次点按 / 上滑，升级抽屉。 */
    SECONDARY_TAP_EXPAND,

    /** 系统返回键；展开态吞并返回栈，优先级高于下滑手势。 */
    BACK_PRESSED,

    /** 下滑手势：跟手下拉关闭抽屉。 */
    SWIPE_DOWN,

    /** 点空白：点遮罩 / 原文空白处关闭。 */
    TAP_SCRIM,
}

/**
 * 锚点身份键（纯数据；只标识「哪段话哪个位置哪个词」，不含几何矩形）。
 *
 * @param paragraphId 段落标识（上层段落序号 / 段哈希）；空串由上层保活，本件不生成。
 * @param offset 命中词在段落内的起始偏移（含）。
 * @param token 命中词原文片段；同段同偏移同词面才判同一锚点。
 */
data class AnchorKey(
    val paragraphId: String,
    val offset: Int,
    val token: String,
) {
    /** 与另一锚点身份逐字段相等；null 不判同。 */
    fun sameAs(other: AnchorKey?): Boolean = other != null &&
        paragraphId == other.paragraphId && offset == other.offset && token == other.token
}

// ---- 抽屉字段段 ----

/**
 * 抽屉可展示段；[rank] 小者保留优先级高，放不下时从 rank 大者先砍。
 *
 * 优先级依据（切片-02:1-11 字段表 + :21 交互铁律）：标题是上屏最低要件，绝不先砍；detail
 * 是抽屉主体；动作按钮承载四类跳转；候选切换行供同名消歧；body 短释义在抽屉内与 detail
 * 重复；出处标注与注音拼音最可牺牲，先砍。
 */
enum class SheetSegment(val rank: Int, val label: String) {

    /** 标题一行摘要：上屏最低要件，裁剪到本段即不允许开抽屉。 */
    HEADLINE(0, "标题一行摘要"),

    /** 抽屉完整内容：detail 主体。 */
    DETAIL(1, "抽屉完整内容"),

    /** 四类跳转动作按钮。 */
    ACTIONS(2, "跳转动作按钮"),

    /** 同名 / 多义候选切换行。 */
    CANDIDATES(3, "候选切换行"),

    /** 气泡短释义 body：抽屉内与 detail 重复，次后砍。 */
    BODY(4, "气泡短释义"),

    /** 出处标注 source。 */
    SOURCE(5, "出处标注"),

    /** 注音 / 拼音 phonetic：最可牺牲，先砍。 */
    PHONETIC(6, "注音拼音"),
    ;

    companion object {
        /** 保留优先级次序：rank 升序，固定不改。 */
        val retentionOrder: List<SheetSegment> = values().sortedBy { it.rank }
    }
}

/**
 * 一段字段的容量探测（不可变纯数据）；段高估值由上层按文案 / 字号档位估算，本件不改字号、
 * 不重排文案，只按估值走固定裁剪次序。
 *
 * @param segment 字段段。
 * @param estimatedHeight 段在抽屉内估算占用高（dp）；非正 / 非有限视为缺探测。
 * @param present 该段在当前内容里是否有值；false 不参与装配。
 */
data class SegmentProbe(
    val segment: SheetSegment,
    val estimatedHeight: Float,
    val present: Boolean,
)

// ---- 请求 / 结论 ----

/**
 * 裁决请求快照（不可变纯数据；同输入两次裁决逐字段相等）。
 *
 * @param current 当前气泡三态。
 * @param trigger 本次触发来源。
 * @param anchor 当前气泡锚点身份；[SheetState.CLOSED] 态为 null。
 * @param incomingAnchor 本次点按带来的新锚点身份；非点按触发为 null。
 * @param usableHeight 半屏可用高度（dp）；60% 上限在装配时乘 [BubbleSheetStint.SHEET_HEIGHT_RATIO]。
 * @param scrollPosition 当前滚动位置标识；只留痕回源，本件不据它改写几何结论。
 * @param orientationChanged 本帧是否发生横竖屏切换。
 * @param reading 是否正在朗读。
 * @param bookOrChapterChanged 是否切书 / 切章（最高优先级覆盖）。
 * @param pageTurned 是否翻页 / 滚动（切片 :21 关闭覆盖）。
 * @param gestureAlsoActive 同帧是否另有下滑手势触发；返回键分支优先，本标志仅留痕不改写结论。
 * @param segments 抽屉字段容量探测清单；空表表示上层未注入探测，抽屉装配交排布件复核。
 */
data class StintRequest(
    val current: SheetState,
    val trigger: SheetTrigger,
    val anchor: AnchorKey?,
    val incomingAnchor: AnchorKey?,
    val usableHeight: Float,
    val scrollPosition: Int,
    val orientationChanged: Boolean,
    val reading: Boolean,
    val bookOrChapterChanged: Boolean,
    val pageTurned: Boolean = false,
    val gestureAlsoActive: Boolean = false,
    val segments: List<SegmentProbe> = emptyList(),
)

/** 锚点留存口径：原样持有 / 身份留存待复算 / 快照释放。 */
enum class AnchorRetention {

    /** 锚点快照原样持有，几何与身份都不变。 */
    HELD,

    /** 锚点身份留存，几何矩形待 [BubbleAnchorPlacer.replay] 按新视口复算。 */
    REPLAYABLE,

    /** 锚点快照释放：关闭还原后 / 翻页失效 / 切书章，不再持有旧锚点。 */
    RELEASED,
}

/** 需上层执行的动作；本件只出动作标记，不直接调平台 API。 */
sealed class UpperAction {

    /** 滚动补偿：把原文让到抽屉口上方；具体补偿量数值取排布件结论。 */
    object CompensateScroll : UpperAction()

    /** 关闭并还原：逆补偿回滚 + replay 复算 + 锚点逐字段比对，位置一字不差。 */
    object RestoreOriginal : UpperAction()

    /** 暂停朗读：抽屉遮挡原文或关闭还原时先暂停；是否续播归上层阅读状态机。 */
    object PauseReading : UpperAction()
}

/**
 * 抽屉字段装配结论（不可变纯数据）。
 *
 * @param availableHeight 抽屉可用预算高（dp）= 可用高 × 60% 上限。
 * @param retained 保留段，按保留优先级排序。
 * @param pruned 裁剪段，先砍者在前（最可牺牲者列首）。
 * @param headlineKept 标题段是否保留；false 时不允许开抽屉。
 * @param applicable 本结论是否适用于抽屉装配；非抽屉态为 false，上层不得消费 retained / pruned。
 * @param reason 装配依据留痕。
 */
data class FieldLayout(
    val availableHeight: Float,
    val retained: List<SheetSegment>,
    val pruned: List<SheetSegment>,
    val headlineKept: Boolean,
    val applicable: Boolean,
    val reason: String,
)

/**
 * 生命周期密封结论（sealed 七分支；调用方按态分支，不允许把任一结论读成 `null` 兜底）。
 *
 * 绘制、字号、候选轮换、跳转执行不在本件，归后置接线层与排布件。
 */
sealed class StintDecision {

    /** 迁移后的三态。 */
    abstract val next: SheetState

    /** 结论锚点身份；关闭 / 强制还原态为 null。 */
    abstract val anchor: AnchorKey?

    /** 锚点留存口径。 */
    abstract val retention: AnchorRetention

    /** 需上层执行的动作清单；空表表示无需动作。 */
    abstract val actions: List<UpperAction>

    /** 抽屉字段装配结论；非抽屉态 [FieldLayout.applicable] 为 false。 */
    abstract val layout: FieldLayout

    /** 返回键是否被吞并：true 表示本气泡层消费返回键，不上溯宿主返回栈。 */
    abstract val consumeBack: Boolean

    /** 裁决依据留痕；非空，可回源是哪条规则收口。 */
    abstract val reason: String

    /** 态保持：锚点与态原样不变（同词重复点 / 幂等上滑 / 降级保持）。 */
    data class Kept(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()

    /** 由关闭态打开：贴字气泡或半屏抽屉。 */
    data class Opened(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()

    /** 贴字气泡升级半屏抽屉。 */
    data class Expanded(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()

    /** 换词重锚：先还原旧锚点，再按新锚点落目标态。 */
    data class Reanchored(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()

    /** 关闭：带不带还原由动作清单区分；[consumeBack] 仅返回键分支为 true。 */
    data class Closed(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()

    /** 切书 / 切章强制还原：旧锚点全释放，最高优先级覆盖。 */
    data class ForcedReset(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()

    /** 非法输入：不补默认态，next 关闭、锚点释放、无动作，原因留痕。 */
    data class Invalid(
        override val next: SheetState,
        override val anchor: AnchorKey?,
        override val retention: AnchorRetention,
        override val actions: List<UpperAction>,
        override val layout: FieldLayout,
        override val consumeBack: Boolean,
        override val reason: String,
    ) : StintDecision()
}
