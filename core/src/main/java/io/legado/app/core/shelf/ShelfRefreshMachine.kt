package io.legado.app.core.shelf

/**
 * 书架刷新指示器状态机（纯函数，归功能侧 core）。
 *
 * 〔职责〕把刷新指示器事件裁决成 [ShelfRefreshState]：下拉距离达阈值进刷新中，未达松手回
 * 空闲；刷新中重复触发幂等不重启计时；成功回流时未满最短展示时长延后收起并回报剩余；失败
 * 进错误态并保留；距离为负、阈值非正、时刻倒退、非法迁移显式拒收。
 *
 * 〔与相邻件的边界〕书目数据回流归 [ShelfReducer]，书目生命周期粗态（含 REFRESHING）归
 * [ShelfState]；失败重试次数与备用地址切换属 RSS 侧 FeedFailover 机器，本件只记错误态、
 * 不做重试编排；动效弹簧参数归 MotionSpec，本件阈值是交互距离与展示时长，不借用弹簧刚度。
 *
 * 〔为什么归 core〕裁决规则是零 android / 零 ui 依赖的纯 JVM 规则，可在纯 JVM 下单测；
 * 视觉侧只发事件、不就地改状态，规则全部收口在这里。
 *
 * 〔不可变承诺〕入参不被改写；同一输入两次裁决结果逐位一致；结果只依赖入参显式值，不依赖
 * Map / Set 的 hash 迭代序；无 IO、无系统时钟、无随机、无可变全局；时刻一律由入参显式传入。
 */
object ShelfRefreshMachine {

    /**
     * 建机入口：校验阈值配置，通过后落空闲态；配置非法落拒绝态。
     *
     * @param config 阈值配置；缺省取 [ShelfRefreshConfig.DEFAULT]
     */
    fun initial(config: ShelfRefreshConfig = ShelfRefreshConfig.DEFAULT): ShelfRefreshState {
        validate(config)?.let { return it }
        return ShelfRefreshState.Idle
    }

    /**
     * 下拉距离更新：负值拒收；距离夹取到上限；达触发距离进刷新中，未达进下拉中。
     *
     * @param state 当前指示器状态
     * @param distancePx 累计下拉距离（px）
     * @param nowMs 事件时刻（毫秒）
     * @param config 阈值配置；缺省取默认配置
     */
    fun pull(
        state: ShelfRefreshState,
        distancePx: Double,
        nowMs: Long,
        config: ShelfRefreshConfig = ShelfRefreshConfig.DEFAULT,
    ): ShelfRefreshState {
        validate(config)?.let { return it }
        if (distancePx < 0.0) {
            return reject(
                ShelfRefreshRejectReason.NEGATIVE_DISTANCE,
                "下拉距离为负：$distancePx，拒绝计入下拉",
            )
        }
        return when (state) {
            is ShelfRefreshState.Idle, is ShelfRefreshState.Pulling ->
                enterPullingOrRefresh(distancePx, nowMs, config)
            // 刷新中 / 完成 / 失败 / 拒绝：手势被吸收，状态原样保留。
            else -> state
        }
    }

    /**
     * 松手：下拉中未达阈值回空闲；其余状态原样保留。
     *
     * @param state 当前指示器状态
     */
    fun release(state: ShelfRefreshState): ShelfRefreshState =
        when (state) {
            is ShelfRefreshState.Pulling -> ShelfRefreshState.Idle
            else -> state
        }

    /**
     * 触发刷新：空闲 / 下拉中 / 完成态转入刷新中；刷新中重复触发幂等，不重启开始时刻。
     *
     * @param state 当前指示器状态
     * @param nowMs 触发时刻（毫秒）；早于刷新中开始时刻落时钟倒退拒收
     * @param config 阈值配置；缺省取默认配置
     */
    fun trigger(
        state: ShelfRefreshState,
        nowMs: Long,
        config: ShelfRefreshConfig = ShelfRefreshConfig.DEFAULT,
    ): ShelfRefreshState {
        validate(config)?.let { return it }
        return when (state) {
            is ShelfRefreshState.Idle,
            is ShelfRefreshState.Pulling,
            is ShelfRefreshState.Completed -> ShelfRefreshState.Refreshing(nowMs)
            is ShelfRefreshState.Refreshing ->
                if (nowMs < state.startedAtMs) {
                    reject(
                        ShelfRefreshRejectReason.CLOCK_REGRESSION,
                        "触发时刻 $nowMs 早于刷新开始时刻 ${state.startedAtMs}，拒绝重启计时",
                    )
                } else {
                    // 幂等：同一轮刷新内重复触发，开始时刻与状态原样保留。
                    state
                }
            // 失败 / 拒绝态保留；重试编排归上层机器，本件不自动重开。
            else -> state
        }
    }

    /**
     * 本轮刷新成功回流：满最短展示时长直接收起回空闲；未满延后收起并回报剩余毫秒。
     *
     * @param state 当前指示器状态；仅刷新中可上报成功
     * @param nowMs 成功时刻（毫秒）；早于开始时刻落时钟倒退拒收
     * @param config 阈值配置；缺省取默认配置
     */
    fun succeed(
        state: ShelfRefreshState,
        nowMs: Long,
        config: ShelfRefreshConfig = ShelfRefreshConfig.DEFAULT,
    ): ShelfRefreshState {
        validate(config)?.let { return it }
        val refreshing = state as? ShelfRefreshState.Refreshing
            ?: return reject(
                ShelfRefreshRejectReason.ILLEGAL_TRANSITION,
                "当前状态不能上报成功：${state::class.simpleName}",
            )
        if (nowMs < refreshing.startedAtMs) {
            return reject(
                ShelfRefreshRejectReason.CLOCK_REGRESSION,
                "成功时刻 $nowMs 早于刷新开始时刻 ${refreshing.startedAtMs}，拒绝结算",
            )
        }
        val elapsed = nowMs - refreshing.startedAtMs
        return if (elapsed >= config.minDisplayMs) {
            ShelfRefreshState.Idle
        } else {
            ShelfRefreshState.Completed(
                startedAtMs = refreshing.startedAtMs,
                remainingMs = config.minDisplayMs - elapsed,
            )
        }
    }

    /**
     * 本轮刷新失败回流：进错误态并保留错误码与细节；错误码空白拒收，不造空白错误态。
     *
     * @param state 当前指示器状态；仅刷新中可上报失败
     * @param errorCode 失败错误码（非空白）
     * @param detail 失败细节；null 归一为空串
     */
    fun fail(
        state: ShelfRefreshState,
        errorCode: String,
        detail: String?,
    ): ShelfRefreshState {
        val code = errorCode.trim()
        if (code.isBlank()) {
            return reject(
                ShelfRefreshRejectReason.ILLEGAL_TRANSITION,
                "失败错误码为空白，拒绝落错误态",
            )
        }
        val refreshing = state as? ShelfRefreshState.Refreshing
            ?: return reject(
                ShelfRefreshRejectReason.ILLEGAL_TRANSITION,
                "当前状态不能上报失败：${state::class.simpleName}",
            )
        return ShelfRefreshState.Failed(
            errorCode = code,
            detail = detail?.trim().orEmpty(),
            startedAtMs = refreshing.startedAtMs,
        )
    }

    /**
     * 延后收起计时推进：完成态按当前时刻重算剩余，归零回空闲；非完成态原样保留。
     *
     * @param state 当前指示器状态
     * @param nowMs 推进时刻（毫秒）；早于开始时刻落时钟倒退拒收
     * @param config 阈值配置；缺省取默认配置
     */
    fun advance(
        state: ShelfRefreshState,
        nowMs: Long,
        config: ShelfRefreshConfig = ShelfRefreshConfig.DEFAULT,
    ): ShelfRefreshState {
        validate(config)?.let { return it }
        val completed = state as? ShelfRefreshState.Completed
            ?: return state
        if (nowMs < completed.startedAtMs) {
            return reject(
                ShelfRefreshRejectReason.CLOCK_REGRESSION,
                "推进时刻 $nowMs 早于刷新开始时刻 ${completed.startedAtMs}，拒绝扣减剩余",
            )
        }
        val remaining = config.minDisplayMs - (nowMs - completed.startedAtMs)
        return if (remaining <= 0L) {
            ShelfRefreshState.Idle
        } else {
            completed.copy(remainingMs = remaining)
        }
    }

    /** 下拉裁决公共段：距离夹取到上限，进度封顶 1；达阈值转刷新中。 */
    private fun enterPullingOrRefresh(
        distancePx: Double,
        nowMs: Long,
        config: ShelfRefreshConfig,
    ): ShelfRefreshState {
        val clamped = distancePx.coerceIn(0.0, config.maxPullDistancePx)
        val progress = (clamped / config.triggerDistancePx).coerceIn(0.0, 1.0)
        // 超上限手势留在下拉中（夹取值回读、进度封顶 1），不武装触发；未超上限且达阈值才进刷新中。
        return if (distancePx <= config.maxPullDistancePx && clamped >= config.triggerDistancePx) {
            ShelfRefreshState.Refreshing(nowMs)
        } else {
            ShelfRefreshState.Pulling(
                requestedPx = distancePx,
                clampedPx = clamped,
                progress = progress,
            )
        }
    }

    /** 阈值配置守卫：触发距离非正、时长为负、上限小于触发距离均整态拒收。 */
    private fun validate(config: ShelfRefreshConfig): ShelfRefreshState.Rejected? {
        if (config.triggerDistancePx <= 0.0) {
            return reject(
                ShelfRefreshRejectReason.NON_POSITIVE_THRESHOLD,
                "触发距离非正：${config.triggerDistancePx}，拒绝裁决",
            )
        }
        if (config.minDisplayMs < 0L) {
            return reject(
                ShelfRefreshRejectReason.NON_POSITIVE_THRESHOLD,
                "最短展示时长为负：${config.minDisplayMs}，拒绝裁决",
            )
        }
        if (config.maxPullDistancePx < config.triggerDistancePx) {
            return reject(
                ShelfRefreshRejectReason.NON_POSITIVE_THRESHOLD,
                "最大下拉 ${config.maxPullDistancePx} 小于触发距离 ${config.triggerDistancePx}，拒绝裁决",
            )
        }
        return null
    }

    /** 组装显式拒绝态；细节纯文本，不带平台异常类型。 */
    private fun reject(
        reason: ShelfRefreshRejectReason,
        detail: String,
    ): ShelfRefreshState.Rejected =
        ShelfRefreshState.Rejected(reason, detail)
}
