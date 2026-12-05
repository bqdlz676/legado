package io.legado.app.core.ink

/**
 * 单笔落墨会话生命周期纯函数裁决器（core 侧纯 JVM：只做会话收口、取消回滚与归属绑定，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [StrokeSessionState] sealed 分支）。
 *
 * 〔口径〕同一序列 + 同一配置逐次复现同一会话结论；本件不持有可变成员、不读系统时钟、
 * 不接平台随机源。触点准入 / 抽稀 / 速度笔宽一律委托 [InkStrokeSampler]，本件不重复几何
 * 与时间闸；跨页切段委托 [InkPageSplitter]；撤销登记口径委托 [InkUndoStack]。
 *
 * 〔两终态出口〕① [StrokeSessionState.Committed]：草稿成立，`requiresUndoRecord = true`，
 * 上层据此压撤销栈；② [StrokeSessionState.Cancelled]：草稿整笔回滚，`requiresUndoRecord = false`，
 * 回滚点数与取消前草稿点数逐一对账。终态（提交 / 取消 / 失败）再收事件原样返回，幂等不二次包装。
 *
 * 〔校验顺序〕配置闸 → 归属标识闸 → 起笔闸 → 触点委托闸 → 提交空笔 / 标识闸 → 取消 / 超时出口。
 * 非法输入原值随失败态回显，不静默夹取、不裸抛、不留空白态。
 */
object InkStrokeSessionMachine {

    /**
     * 状态迁移入口：按事件把旧会话状态推进到下一封闭结论。
     *
     * @param state 当前会话状态；首传 [StrokeSessionState.Idle]。
     * @param event 触发事件；起笔 / 移动 / 提交 / 取消 / 超时五选一。
     * @param samplerConfig 采样阈值配置，原样透传 [InkStrokeSampler]；默认 [StrokeConfig.Default]。
     * @param sessionConfig 会话阈值配置；默认 [StrokeSessionConfig.Default]。
     * @return 迁移后的 [StrokeSessionState] 五分支之一；终态收到无关事件原样返回。
     */
    fun transition(
        state: StrokeSessionState,
        event: StrokeSessionEvent,
        samplerConfig: StrokeConfig = StrokeConfig.Default,
        sessionConfig: StrokeSessionConfig = StrokeSessionConfig.Default,
    ): StrokeSessionState = when (event) {
        is StrokeSessionEvent.Begin -> onBegin(state, event.ownerPageId, sessionConfig)
        is StrokeSessionEvent.Move -> onMove(state, event, samplerConfig)
        is StrokeSessionEvent.Commit -> onCommit(state, event.strokeId)
        StrokeSessionEvent.Cancel -> onCancel(state)
        is StrokeSessionEvent.Timeout -> onTimeout(state, event.timestampMs, samplerConfig)
    }

    // ---- 事件分支 ----

    /**
     * 起笔：空闲态进入草稿态；归属标识空白 / 配置非法落失败态；已在会话或终态原样返回。
     * 重复起笔不重置已采草稿点列。
     */
    private fun onBegin(
        state: StrokeSessionState,
        ownerPageId: String,
        config: StrokeSessionConfig,
    ): StrokeSessionState {
        if (config.draftCap < 1) {
            return StrokeSessionState.Failed(
                reason = StrokeSessionFailureReason.CONFIG_INVALID,
                detail = "会话配置非法：草稿点数上限 draftCap=${config.draftCap} < 1，未进入草稿态",
                retained = emptyList(),
                ownerPageId = null,
            )
        }
        if (ownerPageId.isBlank()) {
            return StrokeSessionState.Failed(
                reason = StrokeSessionFailureReason.ILLEGAL_OWNER,
                detail = "归属页标识空白：会话无法回带页归属，未进入草稿态",
                retained = emptyList(),
                ownerPageId = null,
            )
        }
        return when (state) {
            is StrokeSessionState.Idle -> StrokeSessionState.Drafting(emptyList(), ownerPageId)
            else -> state
        }
    }

    /**
     * 移动：草稿态触点委托采样器准入与抽稀；采样器草稿态回带为会话草稿态，超时 / 超上限 /
     * 采样失败分别落取消或失败出口。未起笔落失败态；终态原样返回。
     */
    private fun onMove(
        state: StrokeSessionState,
        event: StrokeSessionEvent.Move,
        samplerConfig: StrokeConfig,
    ): StrokeSessionState = when (state) {
        is StrokeSessionState.Idle -> StrokeSessionState.Failed(
            reason = StrokeSessionFailureReason.NOT_STARTED,
            detail = "未起笔即收到移动触点 (${event.x}, ${event.y})",
            retained = emptyList(),
            ownerPageId = null,
        )

        is StrokeSessionState.Drafting -> {
            // 会话 Begin 已完成起笔；委托采样器时空草稿对采样中态（空列），首触点按采样器首点
            // 无条件准入口径保留，不能把空草稿折成采样器 Idle，否则采样器按「未起笔」拒收。
            val samplerSeed = if (state.points.isEmpty()) {
                StrokeState.Sampling(emptyList())
            } else {
                StrokeState.Sampling(state.points)
            }
            val samplerState = InkStrokeSampler.transition(
                state = samplerSeed,
                event = StrokeEvent.Move(event.x, event.y, event.timestampMs, event.pressure),
                config = samplerConfig,
            )
            mapSampler(state.ownerPageId, samplerState)
        }

        else -> state
    }

    /**
     * 提交：草稿态收口为成立笔迹；空草稿 / 标识空白落失败态且草稿保留列回显；未起笔落失败态；
     * 终态重复提交幂等原样返回。
     */
    private fun onCommit(state: StrokeSessionState, strokeId: String): StrokeSessionState = when (state) {
        is StrokeSessionState.Idle -> StrokeSessionState.Failed(
            reason = StrokeSessionFailureReason.NOT_STARTED,
            detail = "未起笔即提交笔迹 strokeId=$strokeId",
            retained = emptyList(),
            ownerPageId = null,
        )

        is StrokeSessionState.Drafting -> when {
            state.points.isEmpty() -> StrokeSessionState.Failed(
                reason = StrokeSessionFailureReason.EMPTY_COMMIT,
                detail = "草稿无保留点即提交，无点成笔，strokeId=$strokeId",
                retained = state.points,
                ownerPageId = state.ownerPageId,
            )

            strokeId.isBlank() -> StrokeSessionState.Failed(
                reason = StrokeSessionFailureReason.ILLEGAL_STROKE_ID,
                detail = "提交笔迹标识为空白串，草稿点列未入撤销栈",
                retained = state.points,
                ownerPageId = state.ownerPageId,
            )

            else -> StrokeSessionState.Committed(
                strokeId = strokeId,
                ownerPageId = state.ownerPageId,
                points = state.points,
                pointCount = state.points.size,
            )
        }

        else -> state
    }

    /**
     * 取消：草稿态整笔回滚，丢弃点数 = 取消前草稿保留点数；未起笔取消落失败态；终态原样返回。
     * 取消出口不产撤销记录（[StrokeSessionState.Cancelled.requiresUndoRecord] 恒 `false`）。
     */
    private fun onCancel(state: StrokeSessionState): StrokeSessionState = when (state) {
        is StrokeSessionState.Idle -> StrokeSessionState.Failed(
            reason = StrokeSessionFailureReason.NOT_STARTED,
            detail = "未起笔即取消，无草稿可回滚",
            retained = emptyList(),
            ownerPageId = null,
        )

        is StrokeSessionState.Drafting -> StrokeSessionState.Cancelled(
            ownerPageId = state.ownerPageId,
            discardedCount = state.points.size,
            reason = CancelReason.USER_ABORT,
        )

        else -> state
    }

    /**
     * 超时：草稿态把超时事件透传采样器；采样器判超时结束即按超时取消出口回滚；其余采样结论
     * 原样回落草稿态。未起笔 / 终态原样返回。
     */
    private fun onTimeout(
        state: StrokeSessionState,
        timestampMs: Long,
        samplerConfig: StrokeConfig,
    ): StrokeSessionState = when (state) {
        is StrokeSessionState.Drafting -> {
            val samplerState = InkStrokeSampler.transition(
                state = draftToSampler(state),
                event = StrokeEvent.Timeout(timestampMs),
                config = samplerConfig,
            )
            when (samplerState) {
                is StrokeState.TimedOut -> StrokeSessionState.Cancelled(
                    ownerPageId = state.ownerPageId,
                    discardedCount = samplerState.points.size,
                    reason = CancelReason.SESSION_TIMEOUT,
                )

                else -> state
            }
        }

        else -> state
    }

    // ---- 采样结论映射 ----

    /**
     * 把采样器结论映射回会话结论：采样中 / 已收口回落草稿态；超时落超时取消出口；超上限 /
     * 采样失败落失败态，保留列原样回显。
     */
    private fun mapSampler(ownerPageId: String, samplerState: StrokeState): StrokeSessionState =
        when (samplerState) {
            is StrokeState.Sampling -> StrokeSessionState.Drafting(samplerState.points, ownerPageId)
            is StrokeState.Completed -> StrokeSessionState.Drafting(samplerState.points, ownerPageId)

            is StrokeState.TimedOut -> StrokeSessionState.Cancelled(
                ownerPageId = ownerPageId,
                discardedCount = samplerState.points.size,
                reason = CancelReason.SESSION_TIMEOUT,
            )

            is StrokeState.OverLimit -> StrokeSessionState.Failed(
                reason = StrokeSessionFailureReason.SAMPLE_FAILED,
                detail = "采样点列超上限：attempted=${samplerState.attemptedCount}",
                retained = samplerState.retained,
                ownerPageId = ownerPageId,
            )

            is StrokeState.Failed -> StrokeSessionState.Failed(
                reason = StrokeSessionFailureReason.SAMPLE_FAILED,
                detail = "采样准入失败：${samplerState.reason}，${samplerState.detail}",
                retained = samplerState.retained,
                ownerPageId = ownerPageId,
            )

            is StrokeState.Idle -> StrokeSessionState.Drafting(emptyList(), ownerPageId)
        }

    // ---- 内部工具 ----

    /** 会话草稿态转采样器状态：空草稿对采样器空闲态，否则对采样中态。 */
    private fun draftToSampler(state: StrokeSessionState.Drafting): StrokeState =
        if (state.points.isEmpty()) {
            StrokeState.Idle
        } else {
            StrokeState.Sampling(state.points)
        }
}
