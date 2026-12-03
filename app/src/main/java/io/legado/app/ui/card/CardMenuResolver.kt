package io.legado.app.ui.card

/**
 * WB173 · 卡片长按菜单裁决纯判定器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 校验：空集 / 超上限 / 键空 / 键重复 / 权重非有限 / 未知能力依次显式拒绝，带原因码与定位说明；
 *  - 能力闸：所需能力全部满足、且危险操作已显式放行才进可见池；缺一能力按项自带策略进折叠或隐藏；
 *  - 排序：可见项按权重降序，同权重按键名自然序升序；结果确定、幂等，不依赖集合遍历序与 hashCode 序；
 *  - 可见上限：可见池超过 [CardMenuBudget.MAX_VISIBLE_COUNT] 时，排序尾部收进折叠列表；
 *  - 不臆造降级：折叠 / 隐藏去向只取项自带的 [CardMenuDegrade]，裁决方不替项改策略。
 *
 * 职责边界（W22）：本件只做菜单可用性裁决、降级分流与顺序排定；正文折叠展开归 [CardFoldMachine]，
 * 分享水印位置归 [ShareWatermarkPlacer]，元信息行拼装归 [CardMetaPlanner]，手势触发归 [CardPressMachine]。
 */
object CardMenuResolver {

    /**
     * 纯函数裁决：[context] + [items] → [CardMenuState] 封闭结论；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * @param context 卡片上下文快照。
     * @param items 待裁决菜单项；非法输入落 [CardMenuState.Rejected]。
     * @return 已裁决三列结论或拒绝态之一。
     */
    fun resolve(context: CardMenuContext, items: List<CardMenuItem>): CardMenuState {
        validate(items)?.let { return it }
        return resolveInternally(context, items)
    }

    /**
     * 标签入口裁决：装配层以能力标签串喂入；任一标签未命中 [CardMenuCapability.KNOWN] 封闭全集，
     * 落 [CardMenuRejectReason.UNKNOWN_CAPABILITY]，不静默兜底成默认能力。
     *
     * @param context 卡片上下文快照。
     * @param raw 原始菜单项（标签模型）。
     * @return 已裁决三列结论或拒绝态之一。
     */
    fun resolveRaw(context: CardMenuContext, raw: List<RawCardMenuItem>): CardMenuState {
        val parsed = raw.map { entry ->
            val capabilities = entry.capabilityTags.map { tag ->
                CardMenuCapability.fromTag(tag) ?: return CardMenuState.Rejected(
                    reason = CardMenuRejectReason.UNKNOWN_CAPABILITY,
                    detail = "能力标签「$tag」未命中封闭能力全集 ${CardMenuCapability.KNOWN.map { it.tag }}；须上层回传合法能力标签",
                )
            }.toSet()
            CardMenuItem(
                key = entry.key,
                label = entry.label,
                weight = entry.weight,
                requiredCapabilities = capabilities,
                degrade = entry.degrade,
                isDangerous = entry.isDangerous,
            )
        }
        return resolve(context, parsed)
    }

    /**
     * 事件归约：[CardMenuEvent.Evaluate] 触发一次裁决；纯函数，同输入同结论，重复裁决幂等。
     */
    fun reduce(state: CardMenuState, event: CardMenuEvent): CardMenuState = when (event) {
        is CardMenuEvent.Evaluate -> resolve(event.context, event.items)
    }

    // ---- 内部实现 ----

    /** 输入校验：空集 → 超上限 → 键空 → 键重复 → 权重非有限 → 未知能力；通过返回 `null`。 */
    private fun validate(items: List<CardMenuItem>): CardMenuState.Rejected? {
        if (items.isEmpty()) {
            return CardMenuState.Rejected(
                reason = CardMenuRejectReason.EMPTY_ITEMS,
                detail = "菜单项集为空；须上层先回传至少一个菜单项，不产生空菜单",
            )
        }
        if (items.size > CardMenuBudget.MAX_ITEM_COUNT) {
            return CardMenuState.Rejected(
                reason = CardMenuRejectReason.TOO_MANY_ITEMS,
                detail = "菜单项 ${items.size} 条超上限 ${CardMenuBudget.MAX_ITEM_COUNT}；须上层拆组或收敛项集",
            )
        }
        val blank = items.firstOrNull { it.key.isBlank() }
        if (blank != null) {
            return CardMenuState.Rejected(
                reason = CardMenuRejectReason.BLANK_KEY,
                detail = "存在空白项键（长度 ${blank.key.length}）；项键须非空且全集唯一",
            )
        }
        val seen = HashSet<String>()
        val duplicate = items.firstOrNull { !seen.add(it.key) }
        if (duplicate != null) {
            return CardMenuState.Rejected(
                reason = CardMenuRejectReason.DUPLICATE_KEY,
                detail = "项键「${duplicate.key}」重复；同一键只允许出现一次，归属与点击动作不得歧义",
            )
        }
        val nonFinite = items.firstOrNull { !it.weight.isFinite() }
        if (nonFinite != null) {
            return CardMenuState.Rejected(
                reason = CardMenuRejectReason.NON_FINITE_WEIGHT,
                detail = "项「${nonFinite.key}」权重非有限：${nonFinite.weight}；权重须为有限实数，NaN / 无穷不参与排序",
            )
        }
        val unknown = items.firstOrNull { item ->
            item.requiredCapabilities.any { it !in CardMenuCapability.KNOWN }
        }
        if (unknown != null) {
            return CardMenuState.Rejected(
                reason = CardMenuRejectReason.UNKNOWN_CAPABILITY,
                detail = "项「${unknown.key}」含未识别能力；能力须取自 ${CardMenuCapability.KNOWN.map { it.tag }} 封闭全集",
            )
        }
        return null
    }

    /** 校验通过后的分流与排序：能力闸 → 折叠 / 隐藏分流 → 可见池排序 → 可见上限裁尾部。 */
    private fun resolveInternally(context: CardMenuContext, items: List<CardMenuItem>): CardMenuState {
        val usable = mutableListOf<CardMenuItem>()
        val folded = mutableListOf<CardMenuItem>()
        val hidden = mutableListOf<CardMenuItem>()
        for (item in items) {
            if (itemUsable(item, context)) {
                usable += item
            } else {
                when (item.degrade) {
                    CardMenuDegrade.FOLD -> folded += item
                    CardMenuDegrade.HIDE -> hidden += item
                }
            }
        }
        val ordered = usable.sortedWith(menuComparator)
        val visible = ordered.take(CardMenuBudget.MAX_VISIBLE_COUNT)
        val overflow = ordered.drop(CardMenuBudget.MAX_VISIBLE_COUNT)
        folded += overflow
        return CardMenuState.Resolved(
            visible = visible,
            folded = folded.sortedWith(menuComparator),
            hidden = hidden.sortedWith(menuComparator),
            context = context,
        )
    }

    /**
     * 项是否可用：所需能力全部满足，且危险操作已显式放行；任一不满足即不可用。
     * 危险项额外要求 [CardMenuContext.dangerousArmed]，开关关闭按项自带策略降级。
     */
    private fun itemUsable(item: CardMenuItem, context: CardMenuContext): Boolean {
        if (item.requiredCapabilities.any { !capabilitySatisfied(it, context) }) return false
        if (item.isDangerous && !context.dangerousArmed) return false
        return true
    }

    /** 单条能力与上下文维度比对；能力宇宙封闭，新增能力须先扩枚举再补本分支。 */
    private fun capabilitySatisfied(capability: CardMenuCapability, context: CardMenuContext): Boolean =
        when (capability) {
            CardMenuCapability.EDITABLE -> context.isEditable
            CardMenuCapability.LOCAL -> context.isLocal
            CardMenuCapability.NETWORK -> context.hasNetwork
            CardMenuCapability.SELECTION -> context.selectedCount > 0
        }

    /** 排序比较器：权重降序，同权重按键名自然序升序；纯确定性比较，不触碰 hashCode / 遍历序。 */
    private val menuComparator: Comparator<CardMenuItem> =
        compareByDescending<CardMenuItem> { it.weight }.thenBy { it.key }
}
