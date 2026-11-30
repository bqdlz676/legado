package io.legado.app.core.host.card

/**
 * 卡片交互状态迁移器（纯函数，归功能侧）：当前快照 + 动作 → 下一个快照 + 返回键吞并标记。
 *
 * 为什么归 core：迁移规则是零 android import 的纯 JVM 规则，与
 * [io.legado.app.core.host.ReadingHostReducer] 同类，可在纯 JVM 下单测；
 * 视觉侧不许自己改状态，只能发动作，规则全部收口在这里。
 *
 * 〔写法口径·勿回退〕本 object 实现 [CardHostContract]，但 Kotlin **不把接口内嵌套类型
 * 带进实现体作用域**：裸写 CardHostState / CardHostAction.X 会 Unresolved
 * （CI 两次实红于 46392879867 / 46393607105，口径见 ReadingHost.kt 末尾注释）。
 * 实现体内一律用全限定名 CardHostContract.X。
 */
object CardHostReducer : CardHostContract {

    /**
     * 纯函数迁移：不读全局状态、不调平台 API。
     *
     * 四类必覆盖迁移：
     * ① 点击 → 选中（Tap，空闲 / 可选态 → selected = true）；
     * ② 长按 → 展开（LongPress → expanded = true）；
     * ③ 展开中返回 → 收起（BackPressed 且 expanded → expanded = false，吞并返回键）；
     * ④ 禁用态不响应点击（Disabled / Loading / Offline 事件闸拦截，状态原样）。
     */
    fun reduce(
        state: CardHostContract.CardHostState,
        action: CardHostContract.CardHostAction,
    ): CardHostContract.ReduceResult {
        val blocked = CardHostContract.Contract.blockedInteractions.contains(state.interaction)

        return when (action) {
            // ① 点击 → 选中：降级拦截态原样返回；其余态置选中，交互态转 Selected。
            is CardHostContract.CardHostAction.Tap ->
                if (blocked) result(state)
                else result(state.copy(selected = true, interaction = CardHostContract.CardInteraction.Selected))

            // ② 长按 → 展开：降级拦截态原样返回；展开结论只由本动作置位，点击不展开。
            is CardHostContract.CardHostAction.LongPress ->
                if (blocked) result(state)
                else result(state.copy(expanded = true))

            // 按压开始：拦截态不进 Pressing；否则记按压瞬时态，不动选中 / 展开结论。
            is CardHostContract.CardHostAction.PressStart ->
                if (blocked) result(state)
                else result(state.copy(interaction = CardHostContract.CardInteraction.Pressing))

            // 按压松开：仅 Pressing 态可退出；已选中则回 Selected，否则回 Idle。
            is CardHostContract.CardHostAction.PressRelease ->
                if (state.interaction != CardHostContract.CardInteraction.Pressing) result(state)
                else result(
                    state.copy(
                        interaction = if (state.selected)
                            CardHostContract.CardInteraction.Selected
                        else CardHostContract.CardInteraction.Idle
                    )
                )

            // ③ 展开中返回 → 收起：展开态吞并返回键并收起；收起态不吞并，状态原样交还宿主。
            is CardHostContract.CardHostAction.BackPressed ->
                if (state.expanded) result(state.copy(expanded = false), consumeBack = true)
                else result(state, consumeBack = false)

            // 右滑删除：拦截态不响应；放行时状态不变，删除结果由宿主按动作路由旧 onSwipeDelete。
            is CardHostContract.CardHostAction.SwipeDelete ->
                if (blocked) result(state) else result(state)

            // 次级入口点击（进详情等）：拦截态不响应；放行时状态不变，宿主路由旧 onDetailClick。
            is CardHostContract.CardHostAction.DetailTap ->
                if (blocked) result(state) else result(state)

            // 空态行动按钮：拦截态不响应；放行时状态不变，宿主路由旧 onAction。
            is CardHostContract.CardHostAction.ActionTap ->
                if (blocked) result(state) else result(state)

            // 浮层外部消失：不经过事件闸（遮罩在宿主层），直接置 visible = false。
            is CardHostContract.CardHostAction.DismissRequest ->
                result(state.copy(visible = false))

            // 开关回写：拦截态不响应；放行时状态不变，payload 由宿主读取写回设置项。
            is CardHostContract.CardHostAction.ToggleChecked ->
                if (blocked) result(state) else result(state)

            // 外部显式改可见性：纯透传，不经过选中 / 展开规则。
            is CardHostContract.CardHostAction.SetVisible ->
                result(state.copy(visible = action.visible))

            // 外部数据层推入降级态：原样落地；解除降级由后续动作 / 再一次 ApplyInteraction 完成。
            is CardHostContract.CardHostAction.ApplyInteraction ->
                result(state.copy(interaction = action.next))
        }
    }

    /**
     * 空态变体 × 基座态 → 交互态纯映射（镜像旧 `EmptyStateCard.emptyCardVisualState`，
     * `EmptyStateCard.kt:61-70`）。优先级：禁用 > 离线 > 空变体 > 加载 > 默认。
     *
     * 为什么留在 core：映射规则是零平台依赖的纯函数，与 reducer 同类，可纯 JVM 断言；
     * 旧实现依赖 ui 包的 `ComponentVisualState`，core 镜像为自有 [CardHostContract.CardInteraction]。
     */
    fun resolveEmptyInteraction(
        variant: CardHostContract.EmptyVariant,
        base: CardHostContract.CardInteraction,
    ): CardHostContract.CardInteraction = when {
        base == CardHostContract.CardInteraction.Disabled -> CardHostContract.CardInteraction.Disabled
        variant == CardHostContract.EmptyVariant.Offline -> CardHostContract.CardInteraction.Offline
        variant == CardHostContract.EmptyVariant.NotFound -> CardHostContract.CardInteraction.Empty
        base == CardHostContract.CardInteraction.Loading -> CardHostContract.CardInteraction.Loading
        else -> CardHostContract.CardInteraction.Idle
    }

    /** 组装迁移结果：默认不吞并返回键。 */
    private fun result(
        state: CardHostContract.CardHostState,
        consumeBack: Boolean = false,
    ): CardHostContract.ReduceResult =
        CardHostContract.ReduceResult(next = state, consumeBack = consumeBack)
}
