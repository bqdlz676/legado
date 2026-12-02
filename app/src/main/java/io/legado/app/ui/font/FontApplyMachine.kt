package io.legado.app.ui.font

/**
 * 字体应用状态机：纯函数 reduce，不持有可变状态、不触碰平台类型，普通 JVM 单测可直接驱动。
 *
 * 迁移规则：
 *  - 空闲收到合法请求 → [FontApplyState.Parsing]；非法角色 / 空路径 → [FontApplyState.Failed] 显式分支；
 *  - 解析中 / 回退中加载成功 → [FontApplyState.Applied]；落在系统字体或末档默认上的成功 → [FontApplyState.Degraded]；
 *  - 缺资产 / 超预算 / 加载失败 → 按 [FALLBACK_CHAIN] 逐级下降到下一档；
 *  - 末档仍失败 → [FontApplyState.Failed]（链耗尽，原因结构化）；
 *  - 已应用态重复请求同一角色同一来源 → 状态保持不变（幂等），请求另一角色则重新进入解析。
 *
 * 体积红线不在本件自拟：超预算判定沿用 [FontRole.maxSubsetBytes]（A8 字体子集 ≤200KB），
 * 本件只负责把既有判定结果翻译成状态分支与原因。
 */
object FontApplyMachine {

    /**
     * 回退链固定顺序：内置资产 → 已导入文件 → 系统字体 → 兜底默认。
     * 链序为全机检唯一口径，新增档位必须先改本表，不许在迁移分支里散落下标。
     */
    val FALLBACK_CHAIN: List<FontSourceKind> = listOf(
        FontSourceKind.BUILTIN_ASSET,
        FontSourceKind.IMPORTED_FILE,
        FontSourceKind.SYSTEM_FONT,
        FontSourceKind.FALLBACK_DEFAULT,
    )

    /**
     * 状态迁移入口：纯函数，不修改入参状态与事件，返回迁移后的新状态。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；任何边界都落到 sealed 分支并携带 [FontApplyFailure] 原因
     */
    fun reduce(state: FontApplyState, event: FontApplyEvent): FontApplyState = when (state) {
        is FontApplyState.Idle -> onIdle(event)
        is FontApplyState.Parsing -> onLoading(state, event)
        is FontApplyState.Applied -> onApplied(state, event)
        is FontApplyState.FallingBack -> onFallingBack(state, event)
        is FontApplyState.Degraded -> onDegraded(state, event)
        is FontApplyState.Failed -> onFailed(state, event)
    }

    /** 空闲态：只接受应用请求；其余事件视为非法输入，落失败分支。 */
    private fun onIdle(event: FontApplyEvent): FontApplyState = when (event) {
        is FontApplyEvent.ApplyRequested -> validateRequest(event)
        else -> FontApplyState.Failed(
            role = null,
            failure = FontApplyFailure.InvalidRole("空闲态收到非 ApplyRequested 事件"),
        )
    }

    /** 解析中：成功进已应用；三类失败按链下降；中途改请求则按新请求重校。 */
    private fun onLoading(
        state: FontApplyState.Parsing,
        event: FontApplyEvent,
    ): FontApplyState = when (event) {
        is FontApplyEvent.ApplyRequested -> validateRequest(event)
        is FontApplyEvent.LoadSucceeded -> FontApplyState.Applied(
            role = event.role,
            source = event.source,
            assetName = event.assetName,
            handle = event.handle,
            bytes = event.bytes,
        )
        is FontApplyEvent.AssetMissing -> advance(
            role = state.role,
            currentSource = state.source,
            failure = FontApplyFailure.MissingAsset(event.source, event.detail),
        )
        is FontApplyEvent.OversizeRejected -> advance(
            role = state.role,
            currentSource = state.source,
            failure = FontApplyFailure.Oversize(
                source = event.source,
                assetName = event.assetName,
                bytes = event.bytes,
                budgetBytes = event.budgetBytes,
            ),
        )
        is FontApplyEvent.LoadFailed -> advance(
            role = state.role,
            currentSource = state.source,
            failure = FontApplyFailure.LoadFailure(
                source = event.source,
                assetName = event.assetName,
                cause = event.cause,
            ),
        )
    }

    /** 回退中：成功按来源档位区分自定义子集 / 降级；失败继续沿链下降；改请求则重校。 */
    private fun onFallingBack(
        state: FontApplyState.FallingBack,
        event: FontApplyEvent,
    ): FontApplyState = when (event) {
        is FontApplyEvent.ApplyRequested -> validateRequest(event)
        is FontApplyEvent.LoadSucceeded -> when (event.source) {
            FontSourceKind.SYSTEM_FONT, FontSourceKind.FALLBACK_DEFAULT ->
                FontApplyState.Degraded(
                    role = event.role,
                    appliedSource = event.source,
                    fallback = event.role.fallback,
                    failure = state.failure,
                )
            FontSourceKind.BUILTIN_ASSET, FontSourceKind.IMPORTED_FILE ->
                FontApplyState.Applied(
                    role = event.role,
                    source = event.source,
                    assetName = event.assetName,
                    handle = event.handle,
                    bytes = event.bytes,
                )
        }
        is FontApplyEvent.AssetMissing -> advance(
            role = state.role,
            currentSource = state.nextSource,
            failure = FontApplyFailure.MissingAsset(event.source, event.detail),
        )
        is FontApplyEvent.OversizeRejected -> advance(
            role = state.role,
            currentSource = state.nextSource,
            failure = FontApplyFailure.Oversize(
                source = event.source,
                assetName = event.assetName,
                bytes = event.bytes,
                budgetBytes = event.budgetBytes,
            ),
        )
        is FontApplyEvent.LoadFailed -> advance(
            role = state.role,
            currentSource = state.nextSource,
            failure = FontApplyFailure.LoadFailure(
                source = event.source,
                assetName = event.assetName,
                cause = event.cause,
            ),
        )
    }

    /** 已应用态：重复同一角色同一来源保持幂等；新角色新来源按请求重校。 */
    private fun onApplied(
        state: FontApplyState.Applied,
        event: FontApplyEvent,
    ): FontApplyState = when (event) {
        is FontApplyEvent.ApplyRequested -> {
            if (event.role == state.role && event.source == state.source) {
                state
            } else {
                validateRequest(event)
            }
        }
        else -> state
    }

    /** 已降级态：收到新请求允许重试；其余事件维持降级结果不变。 */
    private fun onDegraded(
        state: FontApplyState.Degraded,
        event: FontApplyEvent,
    ): FontApplyState = when (event) {
        is FontApplyEvent.ApplyRequested -> validateRequest(event)
        else -> state
    }

    /** 失败态：收到合法请求重新进入解析；其余事件维持失败结果不变。 */
    private fun onFailed(
        state: FontApplyState.Failed,
        event: FontApplyEvent,
    ): FontApplyState = when (event) {
        is FontApplyEvent.ApplyRequested -> validateRequest(event)
        else -> state
    }

    /** 请求入口校验：角色缺失 / 路径空白分别落显式失败分支，不抛异常、不留 null。 */
    private fun validateRequest(event: FontApplyEvent.ApplyRequested): FontApplyState {
        val role = event.role
        if (role == null) {
            return FontApplyState.Failed(
                role = null,
                failure = FontApplyFailure.InvalidRole("请求未携带可解析的字体角色"),
            )
        }
        if (event.path.isBlank()) {
            return FontApplyState.Failed(
                role = role,
                failure = FontApplyFailure.EmptyPath(event.source),
            )
        }
        return FontApplyState.Parsing(
            role = role,
            source = event.source,
            path = event.path.trim(),
        )
    }

    /**
     * 沿回退链下降一档；链末耗尽落 [FontApplyFailure.ChainExhausted]。
     * [currentSource] 为当前失败档位，下一档取链表中其后一项。
     */
    private fun advance(
        role: FontRole,
        currentSource: FontSourceKind,
        failure: FontApplyFailure,
    ): FontApplyState {
        val index = FALLBACK_CHAIN.indexOf(currentSource)
        val next = FALLBACK_CHAIN.getOrNull(index + 1)
            ?: return FontApplyState.Failed(
                role = role,
                failure = FontApplyFailure.ChainExhausted(
                    source = currentSource,
                    detail = "回退链已耗尽，末档仍未加载成功",
                ),
            )
        return FontApplyState.FallingBack(
            role = role,
            fromSource = currentSource,
            nextSource = next,
            failure = failure,
        )
    }
}
